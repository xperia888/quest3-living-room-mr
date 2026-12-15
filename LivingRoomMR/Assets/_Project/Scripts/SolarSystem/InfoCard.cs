// 文件位置：Assets/_Project/Scripts/SolarSystem/InfoCard.cs
// 作用：抓起行星时弹出的知识卡片。

using TMPro;
using UnityEngine;
using UnityEngine.UI;

namespace LivingRoomMR.SolarSystem
{
    /// <summary>抓起行星时弹出的知识卡片。</summary>
    public sealed class InfoCard : MonoBehaviour
    {
        private Transform _head;
        private Transform _follow;
        private float _followRadius;
        private TextMeshProUGUI _title;
        private TextMeshProUGUI _body;
        private CanvasGroup _group;
        private float _targetAlpha;

        public static InfoCard Create(Transform parent, TMP_FontAsset font)
        {
            var canvas = WorldUI.CreateCanvas("InfoCard", parent, new Vector2(260f, 150f));
            var card = canvas.gameObject.AddComponent<InfoCard>();
            card._group = canvas.gameObject.AddComponent<CanvasGroup>();
            card._group.alpha = 0f;

            WorldUI.CreatePanel(canvas.transform, new Color(0.04f, 0.07f, 0.18f, 0.88f));

            card._title = WorldUI.CreateText(canvas.transform, "Title", font, 22f, Color.white, TextAlignmentOptions.TopLeft);
            var titleRt = card._title.rectTransform;
            titleRt.anchorMin = new Vector2(0f, 1f);
            titleRt.anchorMax = new Vector2(1f, 1f);
            titleRt.pivot = new Vector2(0.5f, 1f);
            titleRt.sizeDelta = new Vector2(-24f, 34f);
            titleRt.anchoredPosition = new Vector2(0f, -10f);

            card._body = WorldUI.CreateText(canvas.transform, "Body", font, 12f, Color.white, TextAlignmentOptions.TopLeft);
            var bodyRt = card._body.rectTransform;
            bodyRt.anchorMin = Vector2.zero;
            bodyRt.anchorMax = Vector2.one;
            bodyRt.offsetMin = new Vector2(12f, 10f);
            bodyRt.offsetMax = new Vector2(-12f, -48f);
            card._body.lineSpacing = 8f;

            canvas.gameObject.SetActive(false);
            return card;
        }

        /// <summary>显示卡片并跟随某个物体。</summary>
        public void Show(Transform follow, float followRadius, string titleZh, string titleEn, Fact fact, bool chineseFirst)
        {
            _follow = follow;
            _followRadius = followRadius;
            _title.text = chineseFirst
                ? $"{titleZh}  <size=70%><color=#BFD4FF>{titleEn}</color></size>"
                : $"{titleEn}  <size=70%><color=#BFD4FF>{titleZh}</color></size>";
            string first = chineseFirst ? fact.Zh : fact.En;
            string second = chineseFirst ? fact.En : fact.Zh;
            _body.text = $"{first}\n<size=85%><color=#C9D3E8>{second}</color></size>";
            _targetAlpha = 1f;
            gameObject.SetActive(true);
            UpdatePose(true);
        }

        public void UpdateFollowRadius(float radius) => _followRadius = radius;

        public void Hide()
        {
            _targetAlpha = 0f;
        }

        private void LateUpdate()
        {
            UpdatePose(false);
            _group.alpha = Mathf.MoveTowards(_group.alpha, _targetAlpha, Time.deltaTime * 4f);
            if (_targetAlpha <= 0f && _group.alpha <= 0f) gameObject.SetActive(false);
        }

        private void UpdatePose(bool snap)
        {
            if (_head == null) _head = WorldUI.FindHead();
            if (_follow == null || _head == null) return;

            // 放在行星的右上方（从玩家的角度看），不挡住行星
            Vector3 toHead = _head.position - _follow.position;
            toHead.y = 0f;
            if (toHead.sqrMagnitude < 1e-6f) toHead = Vector3.back;
            toHead.Normalize();
            Vector3 right = Vector3.Cross(Vector3.up, toHead);
            Vector3 target = _follow.position
                             + right * (_followRadius + 0.16f)
                             + Vector3.up * (_followRadius + 0.05f)
                             + toHead * 0.05f;

            transform.position = snap ? target : Vector3.Lerp(transform.position, target, 1f - Mathf.Exp(-12f * Time.deltaTime));
            WorldUI.FaceHead(transform, _head);
        }
    }
}
