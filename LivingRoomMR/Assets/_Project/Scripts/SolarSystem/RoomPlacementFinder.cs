// 文件位置：Assets/_Project/Scripts/SolarSystem/RoomPlacementFinder.cs
// 作用：利用 Quest 3 的场景识别（MR Utility Kit），在客厅地板上找一块没有家具的空地放太阳系。
//   - 太阳系是一个圆，先试最大的半径，放不下就逐步缩小
//   - 圆里和圆周上的点都不能在沙发、茶几等家具的范围内，也不能在墙外
//   - 多个位置都可以时，选离玩家最近、并且在玩家前方的位置

using System;
using System.Collections;
using Meta.XR.MRUtilityKit;
using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    public static class RoomPlacementFinder
    {
        public struct Result
        {
            public bool Found;
            public Vector3 Center;   // 地板上的圆心（y = 地板高度）
            public float Radius;     // 可用半径（米）
            public bool FromRoomScan;
        }

        /// <summary>
        /// 等待 MRUK 加载房间数据，然后寻找空地。结果通过 onDone 回调返回。
        /// 找不到房间数据时（比如没做空间设置），会退回到"玩家前方 1.5 米"。
        /// </summary>
        public static IEnumerator Find(Transform head, float maxRadius, float minRadius, float clearance,
            float timeoutSeconds, Action<Result> onDone)
        {
            // 1. 等待 MRUK 加载完成
            float waited = 0f;
            bool loaded = false;
            while (MRUK.Instance == null && waited < timeoutSeconds)
            {
                waited += Time.unscaledDeltaTime;
                yield return null;
            }

            if (MRUK.Instance != null)
            {
                MRUK.Instance.RegisterSceneLoadedCallback(() => loaded = true);
                while (!loaded && waited < timeoutSeconds)
                {
                    waited += Time.unscaledDeltaTime;
                    yield return null;
                }
            }
            else
            {
                Debug.LogWarning("[SolarSystem] 场景里没有 MRUK（MR Utility Kit）。请用 Building Blocks 添加 \"MR Utility Kit\"。将使用默认位置。");
            }

            MRUKRoom room = null;
            if (loaded)
            {
                room = MRUK.Instance.GetCurrentRoom();
                if (room == null && MRUK.Instance.Rooms != null && MRUK.Instance.Rooms.Count > 0)
                {
                    room = MRUK.Instance.Rooms[0];
                }
            }

            if (room == null)
            {
                Debug.LogWarning("[SolarSystem] 没有读取到房间数据（可能还没在头显里做\"空间设置\"）。将放在玩家前方。");
                onDone(Fallback(head, room, minRadius, maxRadius));
                yield break;
            }

            // 2. 在房间里搜索
            float floorY = room.FloorAnchor != null ? room.FloorAnchor.transform.position.y : 0f;
            Bounds bounds = room.GetRoomBounds();
            Vector3 headFlat = FlatHeadPosition(head, floorY);
            Vector3 forward = FlatForward(head);

            const float gridStep = 0.25f;
            const float radiusStep = 0.1f;

            for (float r = maxRadius; r >= minRadius - 0.001f; r -= radiusStep)
            {
                bool found = false;
                Vector3 best = Vector3.zero;
                float bestScore = float.MaxValue;
                int checkedThisFrame = 0;

                for (float x = bounds.min.x + r; x <= bounds.max.x - r; x += gridStep)
                {
                    for (float z = bounds.min.z + r; z <= bounds.max.z - r; z += gridStep)
                    {
                        var c = new Vector3(x, floorY, z);
                        if (CircleIsClear(room, c, r, clearance))
                        {
                            // 打分：离玩家越近越好；在玩家身后扣分；不要正好压在玩家脚下
                            Vector3 toCenter = c - headFlat;
                            float dist = toCenter.magnitude;
                            float behindPenalty = Vector3.Dot(toCenter.normalized, forward) < 0f ? 1.5f : 0f;
                            float underFeetPenalty = dist < r * 0.6f ? 2f : 0f;
                            float score = dist + behindPenalty + underFeetPenalty;
                            if (score < bestScore)
                            {
                                bestScore = score;
                                best = c;
                                found = true;
                            }
                        }

                        // 每帧只检查一部分，避免卡顿
                        if (++checkedThisFrame >= 40)
                        {
                            checkedThisFrame = 0;
                            yield return null;
                        }
                    }
                }

                if (found)
                {
                    onDone(new Result { Found = true, Center = best, Radius = r, FromRoomScan = true });
                    yield break;
                }
            }

            Debug.LogWarning("[SolarSystem] 房间里没有足够大的空地，将使用最小尺寸放在玩家前方。");
            onDone(Fallback(head, room, minRadius, minRadius));
        }

        /// <summary>检查以 c 为圆心、r 为半径的圆是否完全在房间内、并且不碰到家具。</summary>
        private static bool CircleIsClear(MRUKRoom room, Vector3 c, float r, float clearance)
        {
            const int samplesOuter = 16;
            const int samplesInner = 8;
            Vector3 lift = Vector3.up * 0.05f; // 稍微离开地面再检测

            if (!PointIsClear(room, c + lift, clearance)) return false;

            for (int i = 0; i < samplesOuter; i++)
            {
                float a = i * Mathf.PI * 2f / samplesOuter;
                var dir = new Vector3(Mathf.Cos(a), 0f, Mathf.Sin(a));
                if (!PointIsClear(room, c + dir * r + lift, clearance)) return false;
                if (i % 2 == 0 && i / 2 < samplesInner)
                {
                    if (!PointIsClear(room, c + dir * (r * 0.5f) + lift, clearance)) return false;
                }
            }
            return true;
        }

        private static bool PointIsClear(MRUKRoom room, Vector3 p, float clearance)
        {
            if (!room.IsPositionInRoom(p, false)) return false;
            // testVerticalBounds = false：只看俯视的占地面积，家具"脚下"的地板也算被占用
            if (room.IsPositionInSceneVolume(p, false, clearance)) return false;
            return true;
        }

        private static Result Fallback(Transform head, MRUKRoom room, float radius, float maxRadius)
        {
            float floorY = 0f;
            if (room != null && room.FloorAnchor != null) floorY = room.FloorAnchor.transform.position.y;
            Vector3 headFlat = FlatHeadPosition(head, floorY);
            Vector3 forward = FlatForward(head);
            float r = Mathf.Min(radius, maxRadius);
            return new Result
            {
                Found = false,
                Center = headFlat + forward * (r + 0.6f),
                Radius = r,
                FromRoomScan = false
            };
        }

        private static Vector3 FlatHeadPosition(Transform head, float floorY)
        {
            Vector3 p = head != null ? head.position : Vector3.zero;
            p.y = floorY;
            return p;
        }

        private static Vector3 FlatForward(Transform head)
        {
            Vector3 f = head != null ? head.forward : Vector3.forward;
            f.y = 0f;
            if (f.sqrMagnitude < 1e-6f) f = Vector3.forward;
            return f.normalized;
        }
    }
}
