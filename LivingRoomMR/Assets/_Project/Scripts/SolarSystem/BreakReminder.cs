// 文件位置：Assets/_Project/Scripts/SolarSystem/BreakReminder.cs
// 作用：休息提醒。和 SolarSystemApp 挂在同一个物体上。
//   - 每玩一段时间（默认 15 分钟），弹出"休息一下"的提示，行星暂停转动一会儿
//   - 总时长到了（默认 30 分钟），太阳系收起来，提示今天的旅行结束
//   - 摘下头显超过几分钟，算作休息过了，计时重新开始
// Meta 建议：孩子使用头显要经常休息，年龄越小休息越多。

using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    [RequireComponent(typeof(SolarSystemApp))]
    public sealed class BreakReminder : MonoBehaviour
    {
        [Tooltip("每玩多少分钟提醒一次休息。0 表示关闭。")]
        [SerializeField, Range(0f, 60f)] private float remindEveryMinutes = 15f;

        [Tooltip("休息提示显示多少秒（这段时间行星暂停）。")]
        [SerializeField, Range(5f, 120f)] private float reminderSeconds = 20f;

        [Tooltip("一次最多玩多少分钟，到时间太阳系会收起来。0 表示不限制。")]
        [SerializeField, Range(0f, 120f)] private float sessionLimitMinutes = 30f;

        [Tooltip("摘下头显超过多少分钟，算作休息过（重新开始计算下一次提醒）。")]
        [SerializeField, Range(1f, 30f)] private float breakCountsAfterMinutes = 3f;

        [Tooltip("摘下头显超过多少分钟，总时长也重新计算。")]
        [SerializeField, Range(5f, 240f)] private float sessionResetsAfterMinutes = 60f;

        private SolarSystemApp _app;
        private float _sessionSeconds;
        private float _sinceReminderSeconds;
        private float _resumeAt = -1f;
        private float _pausedAtRealtime = -1f;
        private bool _skipNextFrame;
        private bool _sessionOver;

        private void Awake()
        {
            _app = GetComponent<SolarSystemApp>();
        }

        private void Update()
        {
            if (!_app.IsReady || _sessionOver) return;

            if (_skipNextFrame)
            {
                // 从后台回来的第一帧 deltaTime 可能很大，跳过
                _skipNextFrame = false;
                return;
            }

            float dt = Time.unscaledDeltaTime;
            _sessionSeconds += dt;
            _sinceReminderSeconds += dt;

            // 休息提示结束，恢复转动
            if (_resumeAt > 0f && Time.unscaledTime >= _resumeAt)
            {
                _resumeAt = -1f;
                _app.SetPaused(false);
            }

            if (sessionLimitMinutes > 0f && _sessionSeconds >= sessionLimitMinutes * 60f)
            {
                EndSession();
                return;
            }

            if (remindEveryMinutes > 0f && _sinceReminderSeconds >= remindEveryMinutes * 60f)
            {
                _sinceReminderSeconds = 0f;
                _app.SetPaused(true);
                _resumeAt = Time.unscaledTime + reminderSeconds;
                _app.ShowMessage(
                    "休息一下吧！\n眨眨眼睛，看看远处，喝口水。\n<size=70%>Time for a short break! Blink, look far away, and drink some water.</size>",
                    reminderSeconds);
            }
        }

        private void EndSession()
        {
            _sessionOver = true;
            _resumeAt = -1f;
            _app.SetPaused(true);
            _app.SetBodiesVisible(false);
            _app.ShowMessage(
                "今天的太空旅行结束啦！\n请摘下头显，让眼睛好好休息。\n<size=70%>Great job, space explorer! Please take off the headset and rest your eyes.</size>",
                0f);
        }

        private void RestartSession()
        {
            _sessionOver = false;
            _sessionSeconds = 0f;
            _sinceReminderSeconds = 0f;
            _resumeAt = -1f;
            _app.SetPaused(false);
            _app.SetBodiesVisible(true);
            _app.HideMessage();
        }

        // Quest 上摘下头显或按 Meta 键回到主页时会触发
        private void OnApplicationPause(bool paused) => HandleAway(paused);

        private void OnApplicationFocus(bool hasFocus) => HandleAway(!hasFocus);

        private void HandleAway(bool away)
        {
            if (away)
            {
                if (_pausedAtRealtime < 0f) _pausedAtRealtime = Time.realtimeSinceStartup;
                return;
            }

            if (_pausedAtRealtime < 0f) return;
            float awayMinutes = (Time.realtimeSinceStartup - _pausedAtRealtime) / 60f;
            _pausedAtRealtime = -1f;
            _skipNextFrame = true;

            if (awayMinutes >= sessionResetsAfterMinutes)
            {
                RestartSession();
            }
            else if (awayMinutes >= breakCountsAfterMinutes)
            {
                _sinceReminderSeconds = 0f;
            }
        }
    }
}
