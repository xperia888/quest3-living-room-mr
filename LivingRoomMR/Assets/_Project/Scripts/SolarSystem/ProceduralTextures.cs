// 文件位置：Assets/_Project/Scripts/SolarSystem/ProceduralTextures.cs
// 作用：在运行时用代码"画"出太阳、行星和土星环的贴图，不需要下载任何图片素材。
// 以后如果在 SolarSystemApp 里指定了真实贴图（比如 NASA 或 CC 授权的贴图），会优先使用真实贴图。

using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    public static class ProceduralTextures
    {
        // ---------- 公共接口 ----------

        /// <summary>生成等距圆柱投影（经纬度）贴图，适配 Unity 自带球体的 UV。</summary>
        public static Texture2D CreateSurface(SurfaceStyle style, int width = 512, int height = 256, int seed = 0)
        {
            var tex = new Texture2D(width, height, TextureFormat.RGBA32, true)
            {
                name = "Procedural_" + style,
                wrapMode = TextureWrapMode.Repeat,
                filterMode = FilterMode.Trilinear,
                anisoLevel = 2
            };

            var pixels = new Color32[width * height];
            float seedOffset = seed * 17.31f;

            for (int y = 0; y < height; y++)
            {
                // 纬度：-90°（南极）到 +90°（北极）
                float lat = ((y + 0.5f) / height - 0.5f) * Mathf.PI;
                float cosLat = Mathf.Cos(lat);
                float sinLat = Mathf.Sin(lat);

                for (int x = 0; x < width; x++)
                {
                    float lon = (x + 0.5f) / width * Mathf.PI * 2f;
                    // 球面上的 3D 点：用 3D 噪声采样，贴图没有接缝
                    var p = new Vector3(cosLat * Mathf.Cos(lon), sinLat, cosLat * Mathf.Sin(lon));
                    p += new Vector3(seedOffset, seedOffset * 0.7f, seedOffset * 1.3f);

                    Color c = Shade(style, p, lat, lon);
                    pixels[y * width + x] = c;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply(true, true); // 生成 mipmap，并释放 CPU 内存
            return tex;
        }

        /// <summary>
        /// 土星环贴图：横向（u）是从内到外的半径方向。
        /// 由内到外：C 环（暗）→ B 环（亮）→ 卡西尼缝（由网格留空）→ A 环（中等）。
        /// </summary>
        public static Texture2D CreateSaturnRing(int width = 512)
        {
            const int height = 4;
            var tex = new Texture2D(width, height, TextureFormat.RGBA32, true)
            {
                name = "Procedural_SaturnRing",
                wrapMode = TextureWrapMode.Clamp,
                filterMode = FilterMode.Trilinear
            };

            var pixels = new Color32[width * height];
            var baseColor = new Color(0.86f, 0.78f, 0.62f);

            for (int x = 0; x < width; x++)
            {
                float u = (x + 0.5f) / width;
                float r = Mathf.Lerp(SaturnRing.InnerRadius, SaturnRing.OuterRadius, u); // 以土星半径为单位

                float brightness;
                if (r < 1.53f) brightness = 0.40f;        // C 环
                else if (r < 1.95f) brightness = 0.95f;   // B 环
                else if (r < 2.03f) brightness = 0.15f;   // 卡西尼缝（网格里其实是空的）
                else brightness = 0.75f;                  // A 环

                // 细小的同心条纹
                brightness *= 0.8f + 0.2f * Mathf.PerlinNoise(r * 40f, 0.5f);
                brightness *= 0.9f + 0.1f * Mathf.Sin(r * 220f);

                Color c = baseColor * brightness;
                c.a = 1f;
                for (int y = 0; y < height; y++)
                {
                    pixels[y * width + x] = c;
                }
            }

            tex.SetPixels32(pixels);
            tex.Apply(true, true);
            return tex;
        }

        // ---------- 各天体的"画法" ----------

        private static Color Shade(SurfaceStyle style, Vector3 p, float lat, float lon)
        {
            switch (style)
            {
                case SurfaceStyle.Sun: return ShadeSun(p);
                case SurfaceStyle.Mercury: return ShadeMercury(p);
                case SurfaceStyle.Venus: return ShadeVenus(p, lat);
                case SurfaceStyle.Earth: return ShadeEarth(p, lat);
                case SurfaceStyle.Mars: return ShadeMars(p, lat);
                case SurfaceStyle.Jupiter: return ShadeJupiter(p, lat, lon);
                case SurfaceStyle.Saturn: return ShadeSaturn(p, lat);
                case SurfaceStyle.Uranus: return ShadeUranus(p, lat);
                case SurfaceStyle.Neptune: return ShadeNeptune(p, lat, lon);
                default: return Color.gray;
            }
        }

        private static Color ShadeSun(Vector3 p)
        {
            float n = Fbm(p * 6f, 4);
            float spots = Fbm(p * 2f + new Vector3(5f, 0f, 0f), 3);
            var hot = new Color(1.00f, 0.92f, 0.55f);
            var warm = new Color(1.00f, 0.62f, 0.15f);
            Color c = Color.Lerp(warm, hot, n);
            if (spots > 0.72f) c *= 0.75f; // 太阳黑子（简化）
            c.a = 1f;
            return c;
        }

        private static Color ShadeMercury(Vector3 p)
        {
            float n = Fbm(p * 4f, 5);
            float craters = Mathf.Abs(Fbm(p * 9f + Vector3.one * 3f, 3) - 0.5f);
            var dark = new Color(0.35f, 0.33f, 0.31f);
            var light = new Color(0.68f, 0.65f, 0.62f);
            Color c = Color.Lerp(dark, light, n);
            if (craters < 0.04f) c *= 0.8f;
            c.a = 1f;
            return c;
        }

        private static Color ShadeVenus(Vector3 p, float lat)
        {
            // 厚厚的黄色云层，带一点条纹
            float swirl = Fbm(p * 3f, 4);
            float bands = 0.5f + 0.5f * Mathf.Sin(lat * 10f + swirl * 4f);
            var a = new Color(0.93f, 0.82f, 0.55f);
            var b = new Color(0.80f, 0.64f, 0.38f);
            Color c = Color.Lerp(b, a, bands * 0.6f + swirl * 0.4f);
            c.a = 1f;
            return c;
        }

        private static Color ShadeEarth(Vector3 p, float lat)
        {
            float absLatDeg = Mathf.Abs(lat) * Mathf.Rad2Deg;
            float continent = Fbm(p * 1.8f, 5);
            float detail = Fbm(p * 8f, 3);

            var deepOcean = new Color(0.05f, 0.18f, 0.45f);
            var shallow = new Color(0.10f, 0.35f, 0.65f);
            Color c;

            const float landLevel = 0.54f;
            if (continent > landLevel)
            {
                // 陆地：赤道附近偏黄（沙漠），其他地方偏绿
                var green = new Color(0.20f, 0.45f, 0.18f);
                var desert = new Color(0.72f, 0.62f, 0.38f);
                var mountain = new Color(0.45f, 0.40f, 0.32f);
                float desertAmount = Mathf.Clamp01(1f - Mathf.Abs(absLatDeg - 25f) / 15f) * detail;
                c = Color.Lerp(green, desert, desertAmount);
                c = Color.Lerp(c, mountain, Mathf.Clamp01((continent - 0.68f) * 5f));
            }
            else
            {
                c = Color.Lerp(deepOcean, shallow, Mathf.Clamp01((continent - 0.35f) * 4f));
            }

            // 两极冰盖
            if (absLatDeg > 72f + detail * 6f)
            {
                c = new Color(0.95f, 0.97f, 1.00f);
            }

            // 云
            float cloud = Fbm(p * 4f + new Vector3(11f, 3f, 7f), 4);
            float cloudAmount = Mathf.Clamp01((cloud - 0.55f) * 4f) * 0.85f;
            c = Color.Lerp(c, Color.white, cloudAmount);

            c.a = 1f;
            return c;
        }

        private static Color ShadeMars(Vector3 p, float lat)
        {
            float absLatDeg = Mathf.Abs(lat) * Mathf.Rad2Deg;
            float n = Fbm(p * 3f, 5);
            var rust = new Color(0.76f, 0.36f, 0.18f);
            var darkRust = new Color(0.45f, 0.20f, 0.10f);
            var dust = new Color(0.85f, 0.55f, 0.35f);
            Color c = Color.Lerp(darkRust, rust, Mathf.Clamp01(n * 1.6f - 0.2f));
            c = Color.Lerp(c, dust, Mathf.Clamp01((n - 0.6f) * 3f));
            if (absLatDeg > 80f) c = new Color(0.95f, 0.93f, 0.90f); // 极冠
            c.a = 1f;
            return c;
        }

        private static Color ShadeJupiter(Vector3 p, float lat, float lon)
        {
            float turbulence = Fbm(p * 5f, 4) - 0.5f;
            float band = Mathf.Sin(lat * 14f + turbulence * 2.5f);
            var cream = new Color(0.93f, 0.87f, 0.76f);
            var tan = new Color(0.80f, 0.64f, 0.46f);
            var brown = new Color(0.58f, 0.40f, 0.28f);
            Color c = band > 0f ? Color.Lerp(tan, cream, band) : Color.Lerp(tan, brown, -band);

            // 大红斑：南纬约 22°
            float lat0 = -22f * Mathf.Deg2Rad;
            float lon0 = 1.2f;
            float dLon = Mathf.DeltaAngle(lon * Mathf.Rad2Deg, lon0 * Mathf.Rad2Deg) * Mathf.Deg2Rad;
            float dx = dLon / 0.30f;
            float dy = (lat - lat0) / 0.11f;
            float d = Mathf.Sqrt(dx * dx + dy * dy);
            if (d < 1.15f)
            {
                var red = new Color(0.78f, 0.36f, 0.24f);
                var ring = new Color(0.90f, 0.78f, 0.66f);
                float swirl = 0.5f + 0.5f * Mathf.Sin(d * 12f + Mathf.Atan2(dy, dx) * 2f);
                Color spot = Color.Lerp(red, red * 0.85f, swirl);
                if (d > 0.9f) spot = Color.Lerp(spot, ring, (d - 0.9f) / 0.25f);
                c = Color.Lerp(c, spot, Mathf.Clamp01((1.15f - d) * 4f));
            }

            c.a = 1f;
            return c;
        }

        private static Color ShadeSaturn(Vector3 p, float lat)
        {
            float turbulence = Fbm(p * 4f, 3) - 0.5f;
            float band = Mathf.Sin(lat * 12f + turbulence * 1.2f);
            var light = new Color(0.94f, 0.87f, 0.68f);
            var dark = new Color(0.80f, 0.68f, 0.48f);
            Color c = Color.Lerp(dark, light, 0.5f + 0.5f * band);
            c.a = 1f;
            return c;
        }

        private static Color ShadeUranus(Vector3 p, float lat)
        {
            float band = Mathf.Sin(lat * 8f + (Fbm(p * 3f, 3) - 0.5f));
            var a = new Color(0.62f, 0.86f, 0.88f);
            var b = new Color(0.55f, 0.80f, 0.84f);
            Color c = Color.Lerp(b, a, 0.5f + 0.5f * band);
            c.a = 1f;
            return c;
        }

        private static Color ShadeNeptune(Vector3 p, float lat, float lon)
        {
            float turbulence = Fbm(p * 4f, 4) - 0.5f;
            float band = Mathf.Sin(lat * 10f + turbulence * 2f);
            var a = new Color(0.25f, 0.42f, 0.85f);
            var b = new Color(0.16f, 0.28f, 0.70f);
            Color c = Color.Lerp(b, a, 0.5f + 0.5f * band);

            // 一个暗斑（海王星曾被观测到"大暗斑"）
            float lat0 = -20f * Mathf.Deg2Rad;
            float dLon = Mathf.DeltaAngle(lon * Mathf.Rad2Deg, 200f) * Mathf.Deg2Rad;
            float d = Mathf.Sqrt((dLon / 0.25f) * (dLon / 0.25f) + ((lat - lat0) / 0.10f) * ((lat - lat0) / 0.10f));
            if (d < 1f) c = Color.Lerp(c, new Color(0.08f, 0.14f, 0.40f), (1f - d) * 0.9f);

            c.a = 1f;
            return c;
        }

        // ---------- 3D 噪声 ----------

        /// <summary>分形噪声，返回值大约在 0..1 之间。</summary>
        private static float Fbm(Vector3 p, int octaves)
        {
            float sum = 0f;
            float amp = 0.5f;
            float norm = 0f;
            for (int i = 0; i < octaves; i++)
            {
                sum += ValueNoise(p) * amp;
                norm += amp;
                p *= 2.03f;
                amp *= 0.5f;
            }
            return sum / norm;
        }

        /// <summary>平滑的 3D 值噪声，返回 0..1。</summary>
        private static float ValueNoise(Vector3 p)
        {
            int xi = Mathf.FloorToInt(p.x);
            int yi = Mathf.FloorToInt(p.y);
            int zi = Mathf.FloorToInt(p.z);
            float xf = p.x - xi;
            float yf = p.y - yi;
            float zf = p.z - zi;

            float u = xf * xf * (3f - 2f * xf);
            float v = yf * yf * (3f - 2f * yf);
            float w = zf * zf * (3f - 2f * zf);

            float c000 = Hash(xi, yi, zi);
            float c100 = Hash(xi + 1, yi, zi);
            float c010 = Hash(xi, yi + 1, zi);
            float c110 = Hash(xi + 1, yi + 1, zi);
            float c001 = Hash(xi, yi, zi + 1);
            float c101 = Hash(xi + 1, yi, zi + 1);
            float c011 = Hash(xi, yi + 1, zi + 1);
            float c111 = Hash(xi + 1, yi + 1, zi + 1);

            float x00 = Mathf.Lerp(c000, c100, u);
            float x10 = Mathf.Lerp(c010, c110, u);
            float x01 = Mathf.Lerp(c001, c101, u);
            float x11 = Mathf.Lerp(c011, c111, u);
            float y0 = Mathf.Lerp(x00, x10, v);
            float y1 = Mathf.Lerp(x01, x11, v);
            return Mathf.Lerp(y0, y1, w);
        }

        private static float Hash(int x, int y, int z)
        {
            unchecked
            {
                uint h = (uint)x * 374761393u + (uint)y * 668265263u + (uint)z * 2147483647u;
                h = (h ^ (h >> 13)) * 1274126177u;
                h ^= h >> 16;
                return (h & 0x00FFFFFF) / 16777215f;
            }
        }
    }
}
