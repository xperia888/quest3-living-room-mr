// 文件位置：Assets/_Project/Scripts/SolarSystem/FloatingMessage.cs
// 作用：出现在玩家面前的提示卡片（加载提示、休息提醒）。

using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace LivingRoomMR.SolarSystem
{
    /// <summary>出现在玩家面前的提示卡片（加载提示、休息提醒）。</summary>
    public sealed class FloatingMessage : MonoBehaviour
    {
        private Transform _head;
        private TextMeshProUGUI _text;
        private float _hideAt = -1f;
        private float _distance = 0.8f;

        public static FloatingMessage Create(Transform parent, TMP_FontAsset font)
        {
            var canvas = WorldUI.CreateCanvas("FloatingMessage", parent, new Vector2(420f, 200f));
            var msg = canvas.gameObject.AddComponent<FloatingMessage>();
            WorldUI.CreatePanel(canvas.transform, new Color(0.05f, 0.10f, 0.25f, 0.92f));
            msg._text = WorldUI.CreateText(canvas.transform, "Text", font, 22f, Color.white, TextAlignmentOptions.Center);
            WorldUI.Stretch(msg._text.rectTransform, new Vector2(20f, 16f));
            canvas.gameObject.SetActive(false);
            return msg;
        }

        /// <param name="seconds">显示多少秒后自动隐藏；0 或负数表示一直显示。</param>
        public void Show(string text, float seconds, float distance = 0.8f)
        {
            _text.text = text;
            _distance = distance;
            _hideAt = seconds > 0f ? Time.unscaledTime + seconds : -1f;
            gameObject.SetActive(true);
            PlaceInFront(true);
        }

        public void Hide()
        {
            gameObject.SetActive(false);
        }

        public bool IsShowing => gameObject.activeSelf;

        private void LateUpdate()
        {
            if (_hideAt > 0f && Time.unscaledTime >= _hideAt)
            {
                Hide();
                return;
            }
            PlaceInFront(false);
        }

        private void PlaceInFront(bool snap)
        {
            if (_head == null) _head = WorldUI.FindHead();
            if (_head == null) return;
            Vector3 forward = _head.forward;
            forward.y = 0f;
            if (forward.sqrMagnitude < 1e-6f) forward = Vector3.forward;
            forward.Normalize();
            Vector3 target = _head.position + forward * _distance + Vector3.down * 0.05f;
            // 慢慢跟随视线，不会死死贴在脸上
            transform.position = snap ? target : Vector3.Lerp(transform.position, target, 1f - Mathf.Exp(-2f * Time.unscaledDeltaTime));
            WorldUI.FaceHead(transform, _head);
        }
    }
}
