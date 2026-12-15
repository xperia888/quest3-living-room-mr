// 文件位置：Assets/_Project/Scripts/SolarSystem/WorldUI.cs
// 作用：在 3D 空间里显示文字：行星头顶的小名牌、抓起行星时弹出的知识卡片、提示卡片。
// 使用世界空间 Canvas：1 个 Canvas 单位 = 1 毫米，方便按真实尺寸调整文字大小。

using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace LivingRoomMR.SolarSystem
{
    public static class WorldUI
    {
        /// <summary>1 个 Canvas 单位对应 1 毫米。</summary>
        public const float MillimeterScale = 0.001f;

        public static Canvas CreateCanvas(string name, Transform parent, Vector2 sizeMm)
        {
            var go = new GameObject(name, typeof(RectTransform));
            go.transform.SetParent(parent, false);
            var canvas = go.AddComponent<Canvas>();
            canvas.renderMode = RenderMode.WorldSpace;
            canvas.sortingOrder = 10;
            var rt = (RectTransform)go.transform;
            rt.sizeDelta = sizeMm;
            rt.localScale = Vector3.one * MillimeterScale;
            return canvas;
        }

        public static Image CreatePanel(Transform parent, Color color)
        {
            var go = new GameObject("Panel", typeof(RectTransform));
            go.transform.SetParent(parent, false);
            var image = go.AddComponent<Image>();
            image.color = color;
            image.raycastTarget = false;
            Stretch((RectTransform)go.transform, Vector2.zero);
            return image;
        }

        public static TextMeshProUGUI CreateText(Transform parent, string name, TMP_FontAsset font, float fontSizeMm,
            Color color, TextAlignmentOptions alignment)
        {
            var go = new GameObject(name, typeof(RectTransform));
            go.transform.SetParent(parent, false);
            var text = go.AddComponent<TextMeshProUGUI>();
            if (font != null) text.font = font;
            text.fontSize = fontSizeMm;
            text.color = color;
            text.alignment = alignment;
            text.textWrappingMode = TextWrappingModes.Normal;
            text.raycastTarget = false;
            return text;
        }

        public static void Stretch(RectTransform rt, Vector2 paddingMm)
        {
            rt.anchorMin = Vector2.zero;
            rt.anchorMax = Vector2.one;
            rt.offsetMin = paddingMm;
            rt.offsetMax = -paddingMm;
        }

        /// <summary>找到玩家头部（主摄像机）。</summary>
        public static Transform FindHead()
        {
            var cam = Camera.main;
            if (cam != null) return cam.transform;
            var anchor = GameObject.Find("CenterEyeAnchor");
            return anchor != null ? anchor.transform : null;
        }

        /// <summary>让物体正面朝向玩家（只绕竖直轴转，文字不会歪）。</summary>
        public static void FaceHead(Transform t, Transform head)
        {
            if (head == null) return;
            Vector3 toHead = head.position - t.position;
            toHead.y = 0f;
            if (toHead.sqrMagnitude < 1e-6f) return;
            // Canvas 的正面朝 -Z，所以让 +Z 背对玩家
            t.rotation = Quaternion.LookRotation(-toHead.normalized, Vector3.up);
        }
    }
}
