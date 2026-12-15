// 文件位置：Assets/_Project/Scripts/SolarSystem/SolarSystemVisuals.cs
// 作用：创建材质、土星环网格、轨道线等"看得见"的东西。

using System.Collections.Generic;
using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    /// <summary>土星环尺寸（以土星赤道半径为单位），参考 NASA 数据并做了简化。</summary>
    public static class SaturnRing
    {
        public const float InnerRadius = 1.24f;      // C 环内边缘
        public const float CassiniInner = 1.95f;     // 卡西尼缝内边缘（B 环外边缘）
        public const float CassiniOuter = 2.03f;     // 卡西尼缝外边缘（A 环内边缘）
        public const float OuterRadius = 2.27f;      // A 环外边缘

        /// <summary>生成双面的环形网格（中间留出卡西尼缝）。直径 1 的球体对应半径 0.5。</summary>
        public static Mesh CreateMesh(float planetRadius = 0.5f, int segments = 96)
        {
            var vertices = new List<Vector3>();
            var normals = new List<Vector3>();
            var uvs = new List<Vector2>();
            var triangles = new List<int>();

            AddAnnulus(InnerRadius, CassiniInner, planetRadius, segments, vertices, normals, uvs, triangles);
            AddAnnulus(CassiniOuter, OuterRadius, planetRadius, segments, vertices, normals, uvs, triangles);

            var mesh = new Mesh { name = "SaturnRing" };
            mesh.SetVertices(vertices);
            mesh.SetNormals(normals);
            mesh.SetUVs(0, uvs);
            mesh.SetTriangles(triangles, 0);
            mesh.RecalculateBounds();
            return mesh;
        }

        private static void AddAnnulus(float inner, float outer, float planetRadius, int segments,
            List<Vector3> vertices, List<Vector3> normals, List<Vector2> uvs, List<int> triangles)
        {
            float uInner = Mathf.InverseLerp(InnerRadius, OuterRadius, inner);
            float uOuter = Mathf.InverseLerp(InnerRadius, OuterRadius, outer);

            // 正反两面各一套顶点，这样从上面和下面看都能看到环
            for (int side = 0; side < 2; side++)
            {
                int start = vertices.Count;
                Vector3 normal = side == 0 ? Vector3.up : Vector3.down;

                for (int i = 0; i <= segments; i++)
                {
                    float a = (float)i / segments * Mathf.PI * 2f;
                    var dir = new Vector3(Mathf.Cos(a), 0f, Mathf.Sin(a));
                    vertices.Add(dir * inner * planetRadius);
                    vertices.Add(dir * outer * planetRadius);
                    normals.Add(normal);
                    normals.Add(normal);
                    float v = (float)i / segments;
                    uvs.Add(new Vector2(uInner, v));
                    uvs.Add(new Vector2(uOuter, v));
                }

                for (int i = 0; i < segments; i++)
                {
                    int i0 = start + i * 2;
                    int i1 = i0 + 1;
                    int i2 = i0 + 2;
                    int i3 = i0 + 3;
                    if (side == 0)
                    {
                        triangles.Add(i0); triangles.Add(i2); triangles.Add(i1);
                        triangles.Add(i1); triangles.Add(i2); triangles.Add(i3);
                    }
                    else
                    {
                        triangles.Add(i0); triangles.Add(i1); triangles.Add(i2);
                        triangles.Add(i1); triangles.Add(i3); triangles.Add(i2);
                    }
                }
            }
        }
    }

    /// <summary>
    /// 材质工厂。默认复制 Unity 自带球体的材质（URP 项目里就是 URP/Lit），
    /// 这样打包时不会因为着色器被裁剪而变成粉红色。
    /// </summary>
    public sealed class MaterialFactory
    {
        private readonly Material _litTemplate;
        private readonly Material _unlitTemplate;

        public MaterialFactory(Material litOverride, Material unlitOverride)
        {
            _litTemplate = litOverride != null ? litOverride : GetPrimitiveDefaultMaterial();
            _unlitTemplate = unlitOverride;
        }

        public Material CreateLit(Texture texture, Color tint, float smoothness = 0.15f)
        {
            var m = new Material(_litTemplate);
            if (texture != null) m.mainTexture = texture;
            m.color = tint;
            if (m.HasProperty("_Smoothness")) m.SetFloat("_Smoothness", smoothness);  // URP
            if (m.HasProperty("_Glossiness")) m.SetFloat("_Glossiness", smoothness);  // 内置管线
            if (m.HasProperty("_Metallic")) m.SetFloat("_Metallic", 0f);
            return m;
        }

        /// <summary>
        /// 太阳材质：优先用 Unlit（不受光照影响，始终明亮）。
        /// 没有指定 Unlit 材质时，退回 Lit 材质并尝试打开自发光。
        /// </summary>
        public Material CreateSun(Texture texture)
        {
            if (_unlitTemplate != null)
            {
                var unlit = new Material(_unlitTemplate);
                if (texture != null) unlit.mainTexture = texture;
                unlit.color = Color.white;
                return unlit;
            }

            var m = CreateLit(texture, Color.white, 0f);
            m.EnableKeyword("_EMISSION");
            m.globalIlluminationFlags = MaterialGlobalIlluminationFlags.RealtimeEmissive;
            if (m.HasProperty("_EmissionColor")) m.SetColor("_EmissionColor", new Color(1f, 0.85f, 0.6f) * 1.2f);
            if (m.HasProperty("_EmissionMap") && texture != null) m.SetTexture("_EmissionMap", texture);
            return m;
        }

        private static Material GetPrimitiveDefaultMaterial()
        {
            var temp = GameObject.CreatePrimitive(PrimitiveType.Sphere);
            var material = temp.GetComponent<Renderer>().sharedMaterial;
            Object.Destroy(temp);
            return material;
        }
    }

    /// <summary>轨道线工具。</summary>
    public static class OrbitLine
    {
        private static Material s_lineMaterial;

        public static LineRenderer Create(Transform parent, float radius, Color color, float width = 0.004f, int segments = 128)
        {
            var go = new GameObject("OrbitLine");
            go.transform.SetParent(parent, false);
            var lr = go.AddComponent<LineRenderer>();
            lr.useWorldSpace = false;
            lr.loop = true;
            lr.positionCount = segments;
            lr.widthMultiplier = width;
            lr.shadowCastingMode = UnityEngine.Rendering.ShadowCastingMode.Off;
            lr.receiveShadows = false;
            lr.numCapVertices = 0;

            if (s_lineMaterial == null)
            {
                // "Sprites/Default" 在 Unity 的"始终包含的着色器"列表里，打包后不会丢失
                var shader = Shader.Find("Sprites/Default");
                s_lineMaterial = new Material(shader != null ? shader : Shader.Find("Hidden/Internal-Colored"));
            }
            lr.sharedMaterial = s_lineMaterial;
            lr.startColor = color;
            lr.endColor = color;

            for (int i = 0; i < segments; i++)
            {
                float a = (float)i / segments * Mathf.PI * 2f;
                lr.SetPosition(i, new Vector3(Mathf.Cos(a) * radius, 0f, Mathf.Sin(a) * radius));
            }
            return lr;
        }

        public static void SetRadius(LineRenderer lr, float radius)
        {
            int n = lr.positionCount;
            for (int i = 0; i < n; i++)
            {
                float a = (float)i / n * Mathf.PI * 2f;
                lr.SetPosition(i, new Vector3(Mathf.Cos(a) * radius, 0f, Mathf.Sin(a) * radius));
            }
        }
    }
}
