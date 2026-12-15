// 文件位置：Assets/_Project/Scripts/SolarSystem/SolarSystemApp.cs
// 作用：太阳系模式的总控制器。把它挂到场景里一个空物体上就行，其他东西都会在运行时自动生成：
//   1. 等待 Quest 3 识别房间，在地板上找一块空地
//   2. 生成太阳、8 颗行星、土星环、轨道线和名牌
//   3. 处理抓取时的知识卡片、提示信息、暂停
// 所有可以调整的参数都在 Inspector 面板里，带中文说明。

using System.Collections;
using System.Collections.Generic;
using TMPro;
using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    [DisallowMultipleComponent]
    public sealed class SolarSystemApp : MonoBehaviour
    {
        [Header("文字（必填：中文字体）")]
        [Tooltip("用思源黑体 / Noto Sans SC 生成的 TextMeshPro 字体资源。不填的话中文会显示成方块。")]
        [SerializeField] private TMP_FontAsset chineseFont;

        [Tooltip("勾选：中文在上、英文在下；不勾选：英文在上。")]
        [SerializeField] private bool chineseFirst = true;

        [Header("材质（可选）")]
        [Tooltip("太阳用的材质，建议用 URP 的 Unlit 着色器，这样太阳始终是亮的。不填会自动用带自发光的 Lit 材质。")]
        [SerializeField] private Material sunMaterial = null;

        [Tooltip("行星用的材质模板。不填会自动使用项目默认的 Lit 材质。")]
        [SerializeField] private Material planetMaterialOverride = null;

        [Header("真实贴图（可选，不填就用程序生成的贴图）")]
        [SerializeField] private Texture2D sunTexture = null;
        [SerializeField] private Texture2D mercuryTexture = null;
        [SerializeField] private Texture2D venusTexture = null;
        [SerializeField] private Texture2D earthTexture = null;
        [SerializeField] private Texture2D marsTexture = null;
        [SerializeField] private Texture2D jupiterTexture = null;
        [SerializeField] private Texture2D saturnTexture = null;
        [SerializeField] private Texture2D saturnRingTexture = null;
        [SerializeField] private Texture2D uranusTexture = null;
        [SerializeField] private Texture2D neptuneTexture = null;

        [Header("摆放位置")]
        [Tooltip("太阳系最大半径（米）。客厅够大时用这个尺寸。")]
        [SerializeField, Range(0.8f, 3f)] private float maxRadius = 1.8f;

        [Tooltip("太阳系最小半径（米）。空地太小时缩小到这个尺寸。")]
        [SerializeField, Range(0.5f, 1.5f)] private float minRadius = 0.8f;

        [Tooltip("和家具保持的距离（米）。")]
        [SerializeField, Range(0f, 0.5f)] private float furnitureClearance = 0.15f;

        [Tooltip("轨道平面离地面的高度（米）。稍微高一点，孩子更容易弯腰抓到。")]
        [SerializeField, Range(0f, 0.6f)] private float heightAboveFloor = 0.15f;

        [Tooltip("等待房间识别的最长时间（秒），超时就放在玩家前方。")]
        [SerializeField, Range(2f, 20f)] private float sceneLoadTimeout = 8f;

        [Header("大小（米，以最大半径为准，房间小时会按比例缩小）")]
        [Tooltip("太阳在场景里的直径。")]
        [SerializeField] private float sunDiameter = 0.24f;

        [Tooltip("最大的行星（木星）在轨道上的直径。")]
        [SerializeField] private float largestPlanetDiameter = 0.16f;

        [Tooltip("最小的行星在轨道上的最小直径。")]
        [SerializeField] private float smallestPlanetDiameter = 0.04f;

        [Tooltip("拿在手里时，最大的行星（木星）的直径。")]
        [SerializeField] private float inspectLargestDiameter = 0.28f;

        [Tooltip("拿在手里时，最小的行星的直径。")]
        [SerializeField] private float inspectSmallestDiameter = 0.12f;

        [Header("速度")]
        [Tooltip("地球公转一圈用多少秒。其他行星按开普勒定律的规律变慢或变快（做了压缩）。")]
        [SerializeField, Range(10f, 120f)] private float earthOrbitSeconds = 30f;

        [Tooltip("地球自转一圈用多少秒。")]
        [SerializeField, Range(2f, 30f)] private float earthSpinSeconds = 6f;

        [Header("显示")]
        [SerializeField] private bool showNameTags = true;
        [SerializeField] private bool showOrbitLines = true;
        [SerializeField] private Color orbitLineColor = new Color(1f, 1f, 1f, 0.35f);

        [Tooltip("在太阳的位置放一盏点光源，行星会有白天和黑夜两面。")]
        [SerializeField] private bool addSunLight = true;

        [Tooltip("设置一个柔和的环境光，避免行星背光面全黑。")]
        [SerializeField] private bool overrideAmbientLight = true;

        // ---------- 运行时 ----------
        private Transform _center;       // 太阳系中心（在地板上方），移动它就能移动整个太阳系
        private Transform _bodiesRoot;   // 所有天体的父物体（固定不动）
        private readonly List<PlanetBody> _bodies = new List<PlanetBody>();
        private InfoCard _card;
        private PlanetBody _cardOwner;
        private FloatingMessage _message;
        private Transform _head;
        private float _planeY;
        private bool _paused;
        private bool _hasGrabbedOnce;
        private MaterialFactory _materials;

        public Transform Center => _center;
        public Transform BodiesRoot => _bodiesRoot;
        public bool IsPaused => _paused;
        public bool ShowNameTags => showNameTags;
        public bool IsReady { get; private set; }

        private void Awake()
        {
            _center = new GameObject("SolarSystemCenter").transform;
            _center.SetParent(transform, false);
            _bodiesRoot = new GameObject("Bodies").transform;
            _bodiesRoot.SetParent(transform, false);

            if (chineseFont == null)
            {
                try { chineseFont = TMP_Settings.defaultFontAsset; }
                catch (System.Exception) { Debug.LogError("[SolarSystem] 找不到 TextMeshPro 设置，请先导入：Window → TextMeshPro → Import TMP Essential Resources。"); }
                Debug.LogWarning("[SolarSystem] 没有指定中文字体（Chinese Font），中文会显示成方块。请按指南生成 Noto Sans SC 字体资源并拖到 SolarSystemApp 上。");
            }

            _card = InfoCard.Create(transform, chineseFont);
            _message = FloatingMessage.Create(transform, chineseFont);
            _materials = new MaterialFactory(planetMaterialOverride, sunMaterial);
        }

        private IEnumerator Start()
        {
            // 等一帧，让摄像机就位
            yield return null;
            _head = WorldUI.FindHead();

            if (overrideAmbientLight)
            {
                RenderSettings.ambientMode = UnityEngine.Rendering.AmbientMode.Flat;
                RenderSettings.ambientLight = new Color(0.42f, 0.42f, 0.48f);
            }

            ShowMessage("正在识别你的房间…\n<size=70%>Looking at your room…</size>", 0f);

            RoomPlacementFinder.Result placement = default;
            yield return RoomPlacementFinder.Find(_head, maxRadius, minRadius, furnitureClearance, sceneLoadTimeout,
                r => placement = r);

            Build(placement);
            IsReady = true;

            ShowMessage("伸出手，捏住或抓住一颗行星，把它拿起来看看！\n<size=70%>Reach out and grab a planet!</size>", 8f);
        }

        // ---------- 生成太阳系 ----------

        private void Build(RoomPlacementFinder.Result placement)
        {
            float radius = placement.Radius;
            _planeY = placement.Center.y + heightAboveFloor;
            _center.position = new Vector3(placement.Center.x, _planeY, placement.Center.z);
            _center.rotation = Quaternion.identity;

            // 房间越小，天体越小（最小缩到 60%），保证轨道之间不重叠
            float scale = Mathf.Lerp(0.6f, 1f, Mathf.InverseLerp(minRadius, maxRadius, radius));
            Layout layout = ComputeLayout(radius, scale);
            int attempts = 0;
            while (!layout.Fits && attempts++ < 8)
            {
                scale *= 0.9f;
                layout = ComputeLayout(radius, scale);
            }

            // 太阳
            var sunMat = _materials.CreateSun(sunTexture != null ? sunTexture : ProceduralTextures.CreateSurface(SurfaceStyle.Sun));
            var sunData = SolarSystemCatalog.Sun;
            var sun = PlanetBody.Create(this, sunData, sunMat, null, chineseFont,
                orbitRadius: 0f,
                orbitSeconds: 0f,
                spinSeconds: SpinSeconds(sunData.RotationPeriodHours),
                orbitDiameter: layout.SunDiameter,
                inspectDiameter: layout.SunDiameter * 1.1f,
                startAngle: 0f,
                grabbable: true,
                showNameTag: showNameTags);
            _bodies.Add(sun);

            if (addSunLight)
            {
                var lightGo = new GameObject("SunLight");
                lightGo.transform.SetParent(_center, false);
                var light = lightGo.AddComponent<Light>();
                light.type = LightType.Point;
                light.range = radius + 2f;
                light.intensity = 2.0f;
                light.color = new Color(1f, 0.95f, 0.85f);
                light.shadows = LightShadows.None;
            }

            // "不按真实比例"说明
            var note = NameTag.Create(_center, chineseFont, "大小和距离不按真实比例", "Sizes and distances are not to scale");
            note.transform.localPosition = Vector3.up * (layout.SunDiameter + 0.12f);
            note.transform.localScale *= 0.7f;

            // 行星
            Material ringMat = null;
            var planets = SolarSystemCatalog.Planets;
            for (int i = 0; i < planets.Length; i++)
            {
                var data = planets[i];
                Texture2D tex = GetCustomTexture(data.Style);
                if (tex == null) tex = ProceduralTextures.CreateSurface(data.Style, seed: i + 1);
                var mat = _materials.CreateLit(tex, Color.white);

                if (data.HasRings)
                {
                    var ringTex = saturnRingTexture != null ? saturnRingTexture : ProceduralTextures.CreateSaturnRing();
                    ringMat = _materials.CreateLit(ringTex, Color.white, 0.05f);
                }

                // 起始角度错开，不要排成一条线
                float startAngle = Mathf.Repeat(i * 2.39996f, Mathf.PI * 2f); // 黄金角

                var body = PlanetBody.Create(this, data, mat, data.HasRings ? ringMat : null, chineseFont,
                    orbitRadius: layout.OrbitRadii[i],
                    orbitSeconds: earthOrbitSeconds * Mathf.Sqrt(data.OrbitPeriodDays / 365.26f),
                    spinSeconds: SpinSeconds(data.RotationPeriodHours),
                    orbitDiameter: layout.PlanetDiameters[i],
                    inspectDiameter: InspectDiameter(data),
                    startAngle: startAngle,
                    grabbable: true,
                    showNameTag: showNameTags);
                _bodies.Add(body);

                if (showOrbitLines)
                {
                    OrbitLine.Create(_center, layout.OrbitRadii[i], orbitLineColor);
                }
            }

            Debug.Log($"[SolarSystem] 已放置：中心 {_center.position}，半径 {radius:F2} 米，" +
                      $"来自房间识别：{placement.FromRoomScan}，天体缩放 {scale:F2}");
        }

        private struct Layout
        {
            public float SunDiameter;
            public float[] PlanetDiameters;
            public float[] OrbitRadii;
            public bool Fits;
        }

        /// <summary>
        /// 计算每颗行星的直径和轨道半径：
        /// 大小按真实半径的平方根缩放（保留大小顺序，又不会让小行星小到看不见）；
        /// 轨道按顺序排开，间隔一半平均分配、一半按真实距离的平方根分配（外侧行星间隔更大）。
        /// </summary>
        private Layout ComputeLayout(float radius, float scale)
        {
            var planets = SolarSystemCatalog.Planets;
            int n = planets.Length;
            var layout = new Layout
            {
                SunDiameter = sunDiameter * scale,
                PlanetDiameters = new float[n],
                OrbitRadii = new float[n]
            };

            var extents = new float[n];
            for (int i = 0; i < n; i++)
            {
                float k = Mathf.Sqrt(planets[i].RadiusKm / SolarSystemCatalog.LargestPlanetRadiusKm);
                float d = Mathf.Lerp(smallestPlanetDiameter, largestPlanetDiameter, k) * scale;
                layout.PlanetDiameters[i] = d;
                extents[i] = planets[i].HasRings ? d * 0.5f * SaturnRing.OuterRadius : d * 0.5f;
            }

            const float edgeMargin = 0.05f;
            float first = layout.SunDiameter * 0.5f + 0.06f + extents[0];
            float last = radius - edgeMargin - extents[n - 1];

            float required = 0f;
            for (int i = 0; i < n - 1; i++) required += extents[i] + extents[i + 1];
            float free = (last - first) - required;

            const float minGap = 0.025f;
            layout.Fits = free >= minGap * (n - 1);
            free = Mathf.Max(free, 0f);

            // 间隔权重：一半平均，一半按 sqrt(AU) 的差值
            var weights = new float[n - 1];
            float sqrtFirst = Mathf.Sqrt(planets[0].OrbitAU);
            float sqrtSpan = Mathf.Sqrt(planets[n - 1].OrbitAU) - sqrtFirst;
            float weightSum = 0f;
            for (int i = 0; i < n - 1; i++)
            {
                float sqrtStep = (Mathf.Sqrt(planets[i + 1].OrbitAU) - Mathf.Sqrt(planets[i].OrbitAU)) / sqrtSpan;
                weights[i] = 0.5f / (n - 1) + 0.5f * sqrtStep;
                weightSum += weights[i];
            }

            layout.OrbitRadii[0] = first;
            for (int i = 1; i < n; i++)
            {
                float gap = free * weights[i - 1] / weightSum;
                layout.OrbitRadii[i] = layout.OrbitRadii[i - 1] + extents[i - 1] + extents[i] + gap;
            }
            return layout;
        }

        private float InspectDiameter(CelestialBodyData data)
        {
            float k = Mathf.Sqrt(data.RadiusKm / SolarSystemCatalog.LargestPlanetRadiusKm);
            return Mathf.Lerp(inspectSmallestDiameter, inspectLargestDiameter, k);
        }

        private float SpinSeconds(float rotationHours)
        {
            return Mathf.Clamp(earthSpinSeconds * Mathf.Sqrt(rotationHours / 23.93f), 2f, 60f);
        }

        private Texture2D GetCustomTexture(SurfaceStyle style)
        {
            switch (style)
            {
                case SurfaceStyle.Sun: return sunTexture;
                case SurfaceStyle.Mercury: return mercuryTexture;
                case SurfaceStyle.Venus: return venusTexture;
                case SurfaceStyle.Earth: return earthTexture;
                case SurfaceStyle.Mars: return marsTexture;
                case SurfaceStyle.Jupiter: return jupiterTexture;
                case SurfaceStyle.Saturn: return saturnTexture;
                case SurfaceStyle.Uranus: return uranusTexture;
                case SurfaceStyle.Neptune: return neptuneTexture;
                default: return null;
            }
        }

        // ---------- 给 PlanetBody 调用 ----------

        public void ShowInfoCard(PlanetBody body, Fact fact)
        {
            _cardOwner = body;
            _card.Show(body.transform, body.CurrentDiameter * 0.5f, body.Data.NameZh, body.Data.NameEn, fact, chineseFirst);
        }

        public void HideInfoCard(PlanetBody body)
        {
            if (_cardOwner != body) return;
            _card.Hide();
            _cardOwner = null;
        }

        public void UpdateInfoCardRadius(PlanetBody body, float radius)
        {
            if (_cardOwner == body) _card.UpdateFollowRadius(radius);
        }

        public void NotifyGrabbed(PlanetBody body)
        {
            if (!_hasGrabbedOnce)
            {
                _hasGrabbedOnce = true;
                _message.Hide(); // 第一次抓起后，隐藏"伸手抓行星"的提示
            }
        }

        /// <summary>拖动太阳时，整个太阳系跟着移动（保持在同一高度）。</summary>
        public void DragCenter(Vector3 worldPosition)
        {
            _center.position = new Vector3(worldPosition.x, _planeY, worldPosition.z);
        }

        /// <summary>松开太阳时，太阳系中心定在这里。</summary>
        public void MoveCenterTo(Vector3 worldPosition) => DragCenter(worldPosition);

        // ---------- 给休息提醒等功能调用 ----------

        public void SetPaused(bool paused) => _paused = paused;

        public void SetBodiesVisible(bool visible)
        {
            _bodiesRoot.gameObject.SetActive(visible);
            _center.gameObject.SetActive(visible);
            if (!visible) _card.Hide();
        }

        /// <param name="seconds">显示秒数；0 表示一直显示，直到下一条消息或手动隐藏。</param>
        public void ShowMessage(string text, float seconds) => _message.Show(text, seconds);

        public void HideMessage() => _message.Hide();
    }
}
