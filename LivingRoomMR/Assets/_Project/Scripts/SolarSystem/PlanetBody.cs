// 文件位置：Assets/_Project/Scripts/SolarSystem/PlanetBody.cs
// 作用：一颗行星（或太阳）的行为：
//   - 平时沿轨道公转、绕自转轴自转
//   - 手伸过去时稍微变大（提示"可以抓"）
//   - 用手捏住或握住就能拿起来，行星放大，旁边弹出中英文知识卡片
//   - 松手后行星自己飞回轨道
// 抓取功能使用 Meta Interaction SDK 的 Grabbable + HandGrabInteractable，在代码里自动添加，不需要手动配置。

using Oculus.Interaction;
using Oculus.Interaction.Grab;
using Oculus.Interaction.HandGrab;
using TMPro;
using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    public sealed class PlanetBody : MonoBehaviour
    {
        private enum State
        {
            Orbiting,
            Held,
            Returning
        }

        // ---------- 创建时设置的参数 ----------
        public CelestialBodyData Data { get; private set; }

        private SolarSystemApp _app;
        private Transform _visual;       // 缩放这个节点来放大/缩小
        private Transform _spinner;      // 自转
        private SphereCollider _collider;
        private Grabbable _grabbable;
        private NameTag _nameTag;

        private float _orbitRadius;      // 米
        private float _orbitSeconds;     // 公转一圈多少秒
        private float _spinSeconds;      // 自转一圈多少秒
        private float _orbitDiameter;    // 在轨道上的直径（米）
        private float _inspectDiameter;  // 拿在手里时的直径（米）
        private float _orbitAngle;       // 当前公转角度（弧度）

        // ---------- 运行时状态 ----------
        private State _state = State.Orbiting;
        private int _hoverCount;
        private float _currentDiameter;
        private int _factIndex = -1;
        private float _returnTimer;
        private Vector3 _returnStartPos;
        private float _cardHideTime = -1f;

        public bool IsHeld => _state == State.Held;
        public float OrbitRadius => _orbitRadius;
        public float CurrentDiameter => _currentDiameter;

        private const float MinGrabDiameter = 0.12f;   // 碰撞体最小直径，方便小手抓到
        private const float ReturnDuration = 0.9f;     // 飞回轨道用的秒数
        private const float CardLingerSeconds = 2.0f;  // 松手后卡片再停留几秒

        /// <summary>
        /// 创建一个可抓取的天体。
        /// </summary>
        public static PlanetBody Create(SolarSystemApp app, CelestialBodyData data, Material surfaceMaterial,
            Material ringMaterial, TMP_FontAsset font, float orbitRadius, float orbitSeconds, float spinSeconds,
            float orbitDiameter, float inspectDiameter, float startAngle, bool grabbable, bool showNameTag)
        {
            var root = new GameObject(data.NameEn);
            root.SetActive(false); // 先关掉，等所有组件配置好再打开（Interaction SDK 要求在 Start 之前注入依赖）
            root.transform.SetParent(app.BodiesRoot, false);

            // 层级：Root（被抓取移动）→ Visual（缩放）→ Tilt（自转轴倾角）→ Spinner（自转）→ Sphere
            var visual = new GameObject("Visual").transform;
            visual.SetParent(root.transform, false);

            var tilt = new GameObject("Tilt").transform;
            tilt.SetParent(visual, false);
            tilt.localRotation = Quaternion.Euler(0f, 0f, data.AxialTiltDeg);

            var spinner = new GameObject("Spinner").transform;
            spinner.SetParent(tilt, false);

            var sphere = GameObject.CreatePrimitive(PrimitiveType.Sphere);
            sphere.name = "Sphere";
            Destroy(sphere.GetComponent<Collider>()); // 碰撞体放在 Root 上
            sphere.transform.SetParent(spinner, false);
            var sphereRenderer = sphere.GetComponent<MeshRenderer>();
            sphereRenderer.sharedMaterial = surfaceMaterial;
            sphereRenderer.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off;

            if (data.HasRings && ringMaterial != null)
            {
                var ring = new GameObject("Rings");
                ring.transform.SetParent(tilt, false); // 光环跟着倾斜，但不跟着自转
                ring.AddComponent<MeshFilter>().sharedMesh = SaturnRing.CreateMesh();
                var ringRenderer = ring.AddComponent<MeshRenderer>();
                ringRenderer.sharedMaterial = ringMaterial;
                ringRenderer.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off;
            }

            var body = root.AddComponent<PlanetBody>();
            body._app = app;
            body.Data = data;
            body._visual = visual;
            body._spinner = spinner;
            body._orbitRadius = orbitRadius;
            body._orbitSeconds = orbitSeconds;
            body._spinSeconds = spinSeconds;
            body._orbitDiameter = orbitDiameter;
            body._inspectDiameter = inspectDiameter;
            body._orbitAngle = startAngle;
            body._currentDiameter = orbitDiameter;
            visual.localScale = Vector3.one * orbitDiameter;

            // 碰撞体（比看到的球稍大一点，小朋友更容易抓到）
            body._collider = root.AddComponent<SphereCollider>();
            body.UpdateColliderSize();

            if (grabbable)
            {
                var rb = root.AddComponent<Rigidbody>();
                rb.isKinematic = true;
                rb.useGravity = false;

                body._grabbable = root.AddComponent<Grabbable>();
                body._grabbable.InjectOptionalThrowWhenUnselected(false); // 松手不要扔出去，我们自己让它飞回轨道
                body._grabbable.MaxGrabPoints = 1;                        // 只用一只手抓，避免双手把行星拉变形

                var handGrab = root.AddComponent<HandGrabInteractable>();
                handGrab.InjectRigidbody(rb);
                handGrab.InjectOptionalPointableElement(body._grabbable);
                handGrab.InjectSupportedGrabTypes(GrabTypeFlags.All); // 捏（Pinch）和握（Palm）都可以

                body._grabbable.WhenPointerEventRaised += body.HandlePointerEvent;
            }

            if (showNameTag)
            {
                body._nameTag = NameTag.Create(root.transform, font, data.NameZh, data.NameEn);
            }

            root.SetActive(true);
            body.SnapToOrbit();
            return body;
        }

        private void OnDestroy()
        {
            if (_grabbable != null) _grabbable.WhenPointerEventRaised -= HandlePointerEvent;
        }

        // ---------- 抓取事件 ----------

        private void HandlePointerEvent(PointerEvent evt)
        {
            switch (evt.Type)
            {
                case PointerEventType.Hover:
                    _hoverCount++;
                    break;
                case PointerEventType.Unhover:
                    _hoverCount = Mathf.Max(0, _hoverCount - 1);
                    break;
                case PointerEventType.Select:
                    if (_state != State.Held) OnGrabbed();
                    break;
                case PointerEventType.Unselect:
                case PointerEventType.Cancel:
                    if (_state == State.Held && _grabbable.SelectingPointsCount == 0) OnReleased();
                    break;
            }
        }

        private void OnGrabbed()
        {
            _state = State.Held;
            _cardHideTime = -1f;
            _factIndex = (_factIndex + 1) % Data.Facts.Length; // 每次抓起换一条小知识
            _app.ShowInfoCard(this, Data.Facts[_factIndex]);
            _app.NotifyGrabbed(this);
        }

        private void OnReleased()
        {
            if (Data.IsSun)
            {
                // 太阳：松手的位置就是整个太阳系的新中心（可以用来挪动太阳系）
                _state = State.Orbiting;
                _app.MoveCenterTo(transform.position);
            }
            else
            {
                _state = State.Returning;
                _returnTimer = 0f;
                _returnStartPos = transform.position;
            }
            _cardHideTime = Time.time + CardLingerSeconds;
        }

        // ---------- 每帧更新 ----------

        private void Update()
        {
            float dt = Time.deltaTime;
            bool paused = _app.IsPaused;

            // 公转角度一直在走（拿在手里时，它在轨道上的"空位"也在走）
            if (!paused && _orbitSeconds > 0f)
            {
                _orbitAngle += dt * Mathf.PI * 2f / _orbitSeconds;
                if (_orbitAngle > Mathf.PI * 2f) _orbitAngle -= Mathf.PI * 2f;
            }

            // 自转
            if (!paused && _spinSeconds > 0f)
            {
                _spinner.Rotate(Vector3.up, -360f * dt / _spinSeconds, Space.Self);
            }

            // 位置
            switch (_state)
            {
                case State.Orbiting:
                    SnapToOrbit();
                    break;
                case State.Held:
                    if (Data.IsSun) _app.DragCenter(transform.position);
                    break;
                case State.Returning:
                    _returnTimer += dt;
                    float t = Mathf.Clamp01(_returnTimer / ReturnDuration);
                    float eased = t * t * (3f - 2f * t);
                    Vector3 target = OrbitWorldPosition();
                    // 抛物线式飞回，中间稍微抬高
                    Vector3 pos = Vector3.Lerp(_returnStartPos, target, eased);
                    pos.y += Mathf.Sin(t * Mathf.PI) * 0.1f;
                    transform.position = pos;
                    transform.rotation = Quaternion.Slerp(transform.rotation, _app.Center.rotation, eased);
                    if (t >= 1f) _state = State.Orbiting;
                    break;
            }

            // 大小
            float targetDiameter = _state == State.Held ? _inspectDiameter
                : _hoverCount > 0 && _state == State.Orbiting ? _orbitDiameter * 1.2f
                : _orbitDiameter;
            _currentDiameter = Mathf.Lerp(_currentDiameter, targetDiameter, 1f - Mathf.Exp(-10f * dt));
            _visual.localScale = Vector3.one * _currentDiameter;
            UpdateColliderSize();

            // 名牌：拿在手里时隐藏（卡片上已经有名字了）
            if (_nameTag != null)
            {
                _nameTag.SetVisible(_state == State.Orbiting && _app.ShowNameTags);
                float ringFactor = Data.HasRings ? SaturnRing.OuterRadius * 0.6f : 0.5f;
                _nameTag.transform.localPosition = Vector3.up * (_currentDiameter * ringFactor + 0.04f);
            }

            // 知识卡片
            if (_cardHideTime > 0f && Time.time >= _cardHideTime)
            {
                _cardHideTime = -1f;
                _app.HideInfoCard(this);
            }
            else if (_state == State.Held || _cardHideTime > 0f)
            {
                _app.UpdateInfoCardRadius(this, _currentDiameter * 0.5f);
            }
        }

        /// <summary>立即回到轨道上的位置。</summary>
        public void SnapToOrbit()
        {
            transform.position = OrbitWorldPosition();
            transform.rotation = _app.Center.rotation;
        }

        public void SetOrbitRadius(float radius) => _orbitRadius = radius;

        public void SetDiameters(float orbitDiameter, float inspectDiameter)
        {
            _orbitDiameter = orbitDiameter;
            _inspectDiameter = inspectDiameter;
        }

        private Vector3 OrbitWorldPosition()
        {
            var local = new Vector3(Mathf.Cos(_orbitAngle) * _orbitRadius, 0f, Mathf.Sin(_orbitAngle) * _orbitRadius);
            return _app.Center.TransformPoint(local);
        }

        private void UpdateColliderSize()
        {
            if (_collider == null) return;
            float d = Mathf.Max(_currentDiameter * 1.3f, MinGrabDiameter);
            _collider.radius = d * 0.5f;
        }
    }
}
