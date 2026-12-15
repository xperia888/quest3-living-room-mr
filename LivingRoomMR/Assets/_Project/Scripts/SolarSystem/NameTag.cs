// 文件位置：Assets/_Project/Scripts/SolarSystem/NameTag.cs
// 作用：行星头顶的小名牌（中文 + 英文）。

using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace LivingRoomMR.SolarSystem
{
    /// <summary>行星头顶的小名牌（中文 + 英文）。</summary>
    public sealed class NameTag : MonoBehaviour
    {
        private Transform _head;
        private TextMeshProUGUI _text;

        public static NameTag Create(Transform parent, TMP_FontAsset font, string zh, string en)
        {
            var canvas = WorldUI.CreateCanvas("NameTag", parent, new Vector2(140f, 40f));
            var tag = canvas.gameObject.AddComponent<NameTag>();
            tag._text = WorldUI.CreateText(canvas.transform, "Label", font, 15f, Color.white, TextAlignmentOptions.Center);
            WorldUI.Stretch(tag._text.rectTransform, Vector2.zero);
            tag._text.text = $"{zh}\n<size=70%><color=#BFD4FF>{en}</color></size>";
            tag._text.outlineWidth = 0.2f;
            tag._text.outlineColor = new Color32(0, 0, 0, 200);
            return tag;
        }

        public void SetVisible(bool visible)
        {
            if (gameObject.activeSelf != visible) gameObject.SetActive(visible);
        }

        private void LateUpdate()
        {
            if (_head == null) _head = WorldUI.FindHead();
            WorldUI.FaceHead(transform, _head);
        }
    }
}
