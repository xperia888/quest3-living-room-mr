// 文件位置：Assets/_Project/Scripts/SolarSystem/CelestialBodyData.cs
// 作用：太阳和 8 颗行星的科学数据、中英文名称、儿童小知识。
// 数据来源：NASA Planetary Fact Sheet（https://nssdc.gsfc.nasa.gov/planetary/factsheet/）
// 只改这个文件就能调整名称和小知识，不用动其他代码。

using UnityEngine;

namespace LivingRoomMR.SolarSystem
{
    /// <summary>表面贴图风格，用于程序化生成贴图。</summary>
    public enum SurfaceStyle
    {
        Sun,
        Mercury,
        Venus,
        Earth,
        Mars,
        Jupiter,
        Saturn,
        Uranus,
        Neptune
    }

    /// <summary>一条中英双语小知识。</summary>
    public readonly struct Fact
    {
        public readonly string Zh;
        public readonly string En;

        public Fact(string zh, string en)
        {
            Zh = zh;
            En = en;
        }
    }

    /// <summary>一个天体（太阳或行星）的数据。</summary>
    public sealed class CelestialBodyData
    {
        public string Id;
        public string NameZh;
        public string NameEn;

        /// <summary>赤道半径（千米）。</summary>
        public float RadiusKm;

        /// <summary>到太阳的平均距离（天文单位 AU）。太阳为 0。</summary>
        public float OrbitAU;

        /// <summary>公转周期（地球日）。</summary>
        public float OrbitPeriodDays;

        /// <summary>自转周期（小时，取正值；逆向自转由自转轴倾角大于 90° 表示）。</summary>
        public float RotationPeriodHours;

        /// <summary>自转轴倾角（度）。金星 177.4°、天王星 97.8° 表示它们"倒着转"和"躺着转"。</summary>
        public float AxialTiltDeg;

        public SurfaceStyle Style;
        public bool HasRings;
        public Fact[] Facts;

        public bool IsSun => OrbitAU <= 0f;
    }

    /// <summary>太阳系数据目录。</summary>
    public static class SolarSystemCatalog
    {
        public static readonly CelestialBodyData Sun = new CelestialBodyData
        {
            Id = "sun",
            NameZh = "太阳",
            NameEn = "Sun",
            RadiusKm = 695700f,
            OrbitAU = 0f,
            OrbitPeriodDays = 0f,
            RotationPeriodHours = 609.12f,
            AxialTiltDeg = 7.25f,
            Style = SurfaceStyle.Sun,
            Facts = new[]
            {
                new Fact("太阳是一颗恒星，也是离我们最近的恒星。",
                         "The Sun is a star. It is the closest star to us."),
                new Fact("太阳非常大，里面能装下一百多万个地球！",
                         "The Sun is so big that more than one million Earths could fit inside it!"),
                new Fact("太阳光跑到地球大约需要 8 分钟。",
                         "Sunlight takes about 8 minutes to reach Earth."),
            }
        };

        public static readonly CelestialBodyData[] Planets =
        {
            new CelestialBodyData
            {
                Id = "mercury",
                NameZh = "水星",
                NameEn = "Mercury",
                RadiusKm = 2439.7f,
                OrbitAU = 0.387f,
                OrbitPeriodDays = 88.0f,
                RotationPeriodHours = 1407.6f,
                AxialTiltDeg = 0.034f,
                Style = SurfaceStyle.Mercury,
                Facts = new[]
                {
                    new Fact("水星是离太阳最近的行星，也是最小的行星。",
                             "Mercury is the closest planet to the Sun, and the smallest planet."),
                    new Fact("水星跑得最快，绕太阳一圈只要 88 天。",
                             "Mercury is the fastest planet. It goes around the Sun in just 88 days."),
                    new Fact("水星几乎没有空气，所以白天特别热，晚上特别冷。",
                             "Mercury has almost no air, so its days are very hot and its nights are very cold."),
                }
            },
            new CelestialBodyData
            {
                Id = "venus",
                NameZh = "金星",
                NameEn = "Venus",
                RadiusKm = 6051.8f,
                OrbitAU = 0.723f,
                OrbitPeriodDays = 224.7f,
                RotationPeriodHours = 5832.5f,
                AxialTiltDeg = 177.4f,
                Style = SurfaceStyle.Venus,
                Facts = new[]
                {
                    new Fact("金星是太阳系里最热的行星，比水星还要热！",
                             "Venus is the hottest planet in our solar system, even hotter than Mercury!"),
                    new Fact("金星是倒着转的，在金星上太阳从西边升起。",
                             "Venus spins backwards, so on Venus the Sun rises in the west."),
                    new Fact("在夜空里，金星是除了月亮以外最亮的星星。",
                             "Apart from the Moon, Venus is the brightest thing in the night sky."),
                }
            },
            new CelestialBodyData
            {
                Id = "earth",
                NameZh = "地球",
                NameEn = "Earth",
                RadiusKm = 6371.0f,
                OrbitAU = 1.0f,
                OrbitPeriodDays = 365.26f,
                RotationPeriodHours = 23.93f,
                AxialTiltDeg = 23.44f,
                Style = SurfaceStyle.Earth,
                Facts = new[]
                {
                    new Fact("地球是我们的家，是目前知道的唯一有生命的星球。",
                             "Earth is our home. It is the only planet we know that has life."),
                    new Fact("地球表面大约 70% 都是水，所以从太空看是蓝色的。",
                             "About 70% of Earth is covered by water, so it looks blue from space."),
                    new Fact("地球有一颗卫星，就是我们晚上看到的月亮。",
                             "Earth has one moon. It is the Moon we see at night."),
                }
            },
            new CelestialBodyData
            {
                Id = "mars",
                NameZh = "火星",
                NameEn = "Mars",
                RadiusKm = 3389.5f,
                OrbitAU = 1.524f,
                OrbitPeriodDays = 687.0f,
                RotationPeriodHours = 24.62f,
                AxialTiltDeg = 25.19f,
                Style = SurfaceStyle.Mars,
                Facts = new[]
                {
                    new Fact("火星是红色的，因为它的土里有很多铁锈。",
                             "Mars is red because its soil has lots of rust in it."),
                    new Fact("火星上有太阳系最高的火山，叫奥林匹斯山，大约有珠穆朗玛峰的两倍半那么高。",
                             "Mars has the tallest volcano in the solar system, Olympus Mons. It is about two and a half times as tall as Mount Everest."),
                    new Fact("火星有两颗小卫星，叫火卫一和火卫二。",
                             "Mars has two small moons called Phobos and Deimos."),
                }
            },
            new CelestialBodyData
            {
                Id = "jupiter",
                NameZh = "木星",
                NameEn = "Jupiter",
                RadiusKm = 69911f,
                OrbitAU = 5.203f,
                OrbitPeriodDays = 4331f,
                RotationPeriodHours = 9.93f,
                AxialTiltDeg = 3.13f,
                Style = SurfaceStyle.Jupiter,
                Facts = new[]
                {
                    new Fact("木星是太阳系最大的行星，里面能装下 1000 多个地球！",
                             "Jupiter is the biggest planet. More than 1,000 Earths could fit inside it!"),
                    new Fact("木星上的大红斑是一场超级大风暴，比整个地球还大。",
                             "Jupiter's Great Red Spot is a giant storm that is bigger than the whole Earth."),
                    new Fact("木星主要是由气体组成的，没有可以站立的地面。",
                             "Jupiter is made mostly of gas. There is no ground to stand on."),
                }
            },
            new CelestialBodyData
            {
                Id = "saturn",
                NameZh = "土星",
                NameEn = "Saturn",
                RadiusKm = 58232f,
                OrbitAU = 9.537f,
                OrbitPeriodDays = 10747f,
                RotationPeriodHours = 10.66f,
                AxialTiltDeg = 26.73f,
                Style = SurfaceStyle.Saturn,
                HasRings = true,
                Facts = new[]
                {
                    new Fact("土星有美丽的光环，光环是由无数冰块和石头组成的。",
                             "Saturn has beautiful rings made of countless pieces of ice and rock."),
                    new Fact("土星的密度比水还小，如果有一个超级大的浴缸，土星可以浮在水上！",
                             "Saturn is less dense than water. In a giant bathtub, Saturn would float!"),
                    new Fact("土星是太阳系第二大的行星，仅次于木星。",
                             "Saturn is the second biggest planet, after Jupiter."),
                }
            },
            new CelestialBodyData
            {
                Id = "uranus",
                NameZh = "天王星",
                NameEn = "Uranus",
                RadiusKm = 25362f,
                OrbitAU = 19.19f,
                OrbitPeriodDays = 30589f,
                RotationPeriodHours = 17.24f,
                AxialTiltDeg = 97.77f,
                Style = SurfaceStyle.Uranus,
                Facts = new[]
                {
                    new Fact("天王星是躺着转的，它的自转轴几乎倒在一边。",
                             "Uranus spins on its side. It is tipped over almost all the way."),
                    new Fact("天王星是蓝绿色的，因为它的大气里有一种叫甲烷的气体。",
                             "Uranus looks blue-green because of a gas called methane in its air."),
                    new Fact("天王星是第一颗用望远镜发现的行星。",
                             "Uranus was the first planet found with a telescope."),
                }
            },
            new CelestialBodyData
            {
                Id = "neptune",
                NameZh = "海王星",
                NameEn = "Neptune",
                RadiusKm = 24622f,
                OrbitAU = 30.07f,
                OrbitPeriodDays = 59800f,
                RotationPeriodHours = 16.11f,
                AxialTiltDeg = 28.32f,
                Style = SurfaceStyle.Neptune,
                Facts = new[]
                {
                    new Fact("海王星是离太阳最远的行星，绕太阳一圈要 165 年。",
                             "Neptune is the farthest planet from the Sun. One trip around the Sun takes 165 years."),
                    new Fact("海王星上的风是太阳系里最快的，比最强的台风还快得多。",
                             "Neptune has the fastest winds in the solar system, much faster than the strongest hurricane on Earth."),
                    new Fact("科学家先用数学算出海王星在哪里，然后才用望远镜找到它。",
                             "Scientists used math to work out where Neptune was before they found it with a telescope."),
                }
            },
        };

        /// <summary>木星半径，用于把行星大小归一化。</summary>
        public const float LargestPlanetRadiusKm = 69911f;

        /// <summary>海王星距离，用于把轨道距离归一化。</summary>
        public const float OutermostOrbitAU = 30.07f;
    }
}
