SET NAMES utf8mb4;
-- ============================================================================
-- 演示数据增强：多城市场馆 + 场地 + 未来两周可预约时段
-- 依赖：02-venue.sql 已执行（本脚本在 init 目录中按文件名顺序最后执行）
-- 特性：幂等，可重复执行；重复执行不会产生重复场馆/场地/时段
-- 手动执行（数据库已初始化、不想重建 volume 时）：
--   docker exec -i fitvenue-mysql mysql -uroot -pfitvenue123 --default-character-set=utf8mb4 \
--     < docker/mysql/init/05-demo-venues.sql
-- 执行后需要刷新 Redis（GEO / 热门榜 / 日历缓存），命令见文件末尾注释
-- ============================================================================
USE `fitvenue_venue`;

-- ---------------------------------------------------------------------------
-- 1. 场馆：覆盖前端城市下拉中的 8 个城市，价格/营业时间/标签均有差异
--    id 从 101 起，避开 02-venue.sql 预置的 1、2，也不影响后续自增 id
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `t_venue`
(`id`, `name`, `city`, `district`, `address`, `lng`, `lat`, `cover`, `intro`, `tags`,
 `open_time`, `close_time`, `base_price_cents`, `avg_score`, `review_count`, `status`,
 `created_at`, `updated_at`, `deleted`)
VALUES
(101, '西溪网球中心',       '杭州', '西湖区',   '文二西路 777 号',        120.085000, 30.284000, NULL, '4 片室外硬地网球场，夜间照明充足，提供教练预约与球拍租赁。',                 '网球,室外,灯光,教练服务',         '07:00:00', '22:00:00',  8500, 0.0, 0, 1, NOW(), NOW(), 0),
(102, '拱墅全民健身羽毛球馆', '杭州', '拱墅区',   '莫干山路 1188 号',       120.148000, 30.312000, NULL, '5 片标准羽毛球场，中央空调与淋浴间，工作日午间有优惠时段。',                 '羽毛球,空调,淋浴,停车位',         '06:00:00', '22:00:00',  3800, 0.0, 0, 1, NOW(), NOW(), 0),
(103, '滨江篮球公园',       '杭州', '滨江区',   '江陵路 88 号',           120.211000, 30.208000, NULL, '室内篮球馆 3 片全场，专业木地板与更衣室，支持整场包场。',                   '篮球,室内,木地板,更衣室',         '08:00:00', '22:00:00',  8000, 0.0, 0, 1, NOW(), NOW(), 0),
(104, '朝阳羽毛球中心',     '北京', '朝阳区',   '工人体育场北路 8 号',     116.448000, 39.932000, NULL, '6 片国际标准羽毛球场地，专业地胶与防眩灯光，地铁 10 号线直达。',             '羽毛球,空调,专业灯光,淋浴',       '06:00:00', '23:00:00',  5500, 0.0, 0, 1, NOW(), NOW(), 0),
(105, '海淀网球公园',       '北京', '海淀区',   '中关村南大街 27 号',      116.323000, 39.981000, NULL, '4 片室外网球场，含 2 片夜场灯光场，提供青少年培训课程。',                   '网球,室外,夜场灯光,教练服务',     '07:00:00', '22:00:00',  9000, 0.0, 0, 1, NOW(), NOW(), 0),
(106, '五棵松篮球馆',       '北京', '海淀区',   '复兴路 69 号',           116.281000, 39.908000, NULL, '3 片专业篮球全场，赛事级木地板，配备更衣室与停车场。',                     '篮球,专业木地板,更衣室,停车位',   '08:00:00', '23:00:00', 12000, 0.0, 0, 1, NOW(), NOW(), 0),
(107, '静安羽毛球馆',       '上海', '静安区',   '南京西路 1266 号',       121.452000, 31.229000, NULL, '5 片羽毛球场，恒温空调，位于市中心商圈，地铁 2/12/13 号线可达。',           '羽毛球,空调,淋浴,地铁直达',       '06:00:00', '22:00:00',  6000, 0.0, 0, 1, NOW(), NOW(), 0),
(108, '浦东篮球中心',       '上海', '浦东新区', '世纪大道 100 号',         121.523000, 31.234000, NULL, '4 片室内篮球场，标准篮架与电子记分牌，支持企业团建包场。',                 '篮球,室内,更衣室,饮水',           '08:00:00', '22:00:00', 10000, 0.0, 0, 1, NOW(), NOW(), 0),
(109, '徐汇网球俱乐部',     '上海', '徐汇区',   '衡山路 811 号',          121.437000, 31.192000, NULL, '3 片室外网球场，红土风格场地，提供会员储物柜与淋浴。',                     '网球,室外,灯光,会员服务',         '07:00:00', '22:00:00',  8800, 0.0, 0, 1, NOW(), NOW(), 0),
(110, '天河羽毛球馆',       '广州', '天河区',   '天河路 299 号',          113.327000, 23.132000, NULL, '6 片羽毛球场，通风良好，靠近体育中心与地铁 1/3 号线。',                     '羽毛球,空调,淋浴,停车位',         '06:00:00', '22:00:00',  4500, 0.0, 0, 1, NOW(), NOW(), 0),
(111, '番禺篮球公园',       '广州', '番禺区',   '市桥街光明北路 66 号',    113.363000, 22.943000, NULL, '3 片室外篮球场，夜间灯光开放，免费停车。',                                 '篮球,室外,灯光,更衣室',           '08:00:00', '22:00:00',  7000, 0.0, 0, 1, NOW(), NOW(), 0),
(112, '南山羽毛球馆',       '深圳', '南山区',   '科技园科苑路 15 号',      113.941000, 22.540000, NULL, '5 片羽毛球场，科技园核心区，午休与下班后的时段较为抢手。',                 '羽毛球,空调,淋浴,地铁直达',       '06:00:00', '22:00:00',  6500, 0.0, 0, 1, NOW(), NOW(), 0),
(113, '深圳湾网球中心',     '深圳', '南山区',   '滨海大道 3001 号',       113.954000, 22.517000, NULL, '4 片室外网球场，临近深圳湾公园，夜场灯光与海景兼顾。',                     '网球,室外,海景,夜场灯光',         '07:00:00', '22:00:00',  9800, 0.0, 0, 1, NOW(), NOW(), 0),
(114, '锦江羽毛球馆',       '成都', '锦江区',   '红星路三段 1 号',        104.071000, 30.652000, NULL, '5 片羽毛球场，春熙路商圈步行可达，提供淋浴与球具租赁。',                   '羽毛球,空调,淋浴,商圈',           '06:00:00', '22:00:00',  4000, 0.0, 0, 1, NOW(), NOW(), 0),
(115, '武侯网球中心',       '成都', '武侯区',   '领事馆路 12 号',         104.051000, 30.632000, NULL, '3 片室外网球场，含 1 片灯光夜场，提供私教课程。',                           '网球,室外,灯光,教练服务',         '07:00:00', '22:00:00',  7600, 0.0, 0, 1, NOW(), NOW(), 0),
(116, '光谷羽毛球馆',       '武汉', '洪山区',   '光谷广场 36 号',         114.401000, 30.507000, NULL, '5 片羽毛球场，光谷商圈核心，工作日午间有折扣。',                           '羽毛球,空调,停车位,淋浴',         '06:00:00', '22:00:00',  3800, 0.0, 0, 1, NOW(), NOW(), 0),
(117, '汉阳网球中心',       '武汉', '汉阳区',   '鹦鹉大道 128 号',        114.253000, 30.553000, NULL, '2 片室外网球场，靠近汉阳江滩，夜间灯光开放至 21:30。',                     '网球,室外,灯光',                  '09:00:00', '21:30:00',  7200, 0.0, 0, 1, NOW(), NOW(), 0),
(118, '新街口羽毛球馆',     '南京', '秦淮区',   '中山南路 88 号',         118.784000, 32.041000, NULL, '5 片羽毛球场，新街口地铁站步行 5 分钟，空调与淋浴齐全。',                   '羽毛球,空调,淋浴,地铁直达',       '06:00:00', '22:00:00',  4200, 0.0, 0, 1, NOW(), NOW(), 0),
(119, '河西篮球公园',       '南京', '建邺区',   '江东中路 222 号',        118.743000, 32.008000, NULL, '3 片室内篮球场，木地板与专业照明，适合半场/全场约战。',                     '篮球,室内,木地板,更衣室',         '08:00:00', '22:00:00',  6800, 0.0, 0, 1, NOW(), NOW(), 0);

-- ---------------------------------------------------------------------------
-- 2. 场地：按「场馆 → 场地数 → 运动类型」生成，id 固定为 1001 起
--    每个场馆每片场地一条，命名如「1号羽毛球场 / 2号篮球场」
-- ---------------------------------------------------------------------------
CREATE TEMPORARY TABLE `tmp_seed_court` (
    `venue_id`    BIGINT      NOT NULL,
    `court_count` INT         NOT NULL,
    `sport_type`  VARCHAR(16) NOT NULL,
    PRIMARY KEY (`venue_id`)
);

INSERT INTO `tmp_seed_court` (`venue_id`, `court_count`, `sport_type`) VALUES
(101, 4, 'TENNIS'),
(102, 5, 'BADMINTON'),
(103, 3, 'BASKETBALL'),
(104, 6, 'BADMINTON'),
(105, 4, 'TENNIS'),
(106, 3, 'BASKETBALL'),
(107, 5, 'BADMINTON'),
(108, 4, 'BASKETBALL'),
(109, 3, 'TENNIS'),
(110, 6, 'BADMINTON'),
(111, 3, 'BASKETBALL'),
(112, 5, 'BADMINTON'),
(113, 4, 'TENNIS'),
(114, 5, 'BADMINTON'),
(115, 3, 'TENNIS'),
(116, 5, 'BADMINTON'),
(117, 2, 'TENNIS'),
(118, 5, 'BADMINTON'),
(119, 3, 'BASKETBALL');

INSERT IGNORE INTO `t_court` (`id`, `venue_id`, `name`, `sport_type`, `status`, `created_at`, `updated_at`)
SELECT 1000 + ROW_NUMBER() OVER (ORDER BY t.`venue_id`, n.`n`) AS `id`,
       t.`venue_id`,
       CONCAT(n.`n`, '号',
              CASE t.`sport_type`
                  WHEN 'BADMINTON' THEN '羽毛球场'
                  WHEN 'BASKETBALL' THEN '篮球场'
                  ELSE '网球场'
              END),
       t.`sport_type`,
       1, NOW(), NOW()
FROM `tmp_seed_court` t
JOIN (SELECT 1 AS `n` UNION ALL SELECT 2 UNION ALL SELECT 3
      UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6) n
  ON n.`n` <= t.`court_count`;

DROP TEMPORARY TABLE `tmp_seed_court`;

-- 原有两家场馆也补足场地，保证多场地切换/并发抢场都能测试
INSERT IGNORE INTO `t_court` (`id`, `venue_id`, `name`, `sport_type`, `status`, `created_at`, `updated_at`)
VALUES (1079, 1, '4号羽毛球场', 'BADMINTON',  1, NOW(), NOW()),
       (1080, 1, '5号羽毛球场', 'BADMINTON',  1, NOW(), NOW()),
       (1081, 2, '2号篮球场',   'BASKETBALL', 1, NOW(), NOW()),
       (1082, 2, '3号篮球场',   'BASKETBALL', 1, NOW(), NOW());

-- ---------------------------------------------------------------------------
-- 3. 时段：为所有启用场地生成「今天剩余时段 ~ 今天+14 天」的整点时段
--    价格规则与 SlotPriceCalculator 一致：周末 ×1.2、高峰 17:00-22:00 ×1.5，
--    可叠加，向上取整到元；已存在的 (court_id, slot_date, start_time) 自动跳过
-- ---------------------------------------------------------------------------
INSERT IGNORE INTO `t_time_slot`
(`court_id`, `venue_id`, `slot_date`, `start_time`, `end_time`, `price_cents`,
 `status`, `version`, `created_at`, `updated_at`)
SELECT c.`id`,
       c.`venue_id`,
       CURDATE() + INTERVAL d.`n` DAY,
       MAKETIME(h.`n`, 0, 0),
       MAKETIME(h.`n` + 1, 0, 0),
       CAST(CEIL(v.`base_price_cents`
                 * IF(DAYOFWEEK(CURDATE() + INTERVAL d.`n` DAY) IN (1, 7), 1.2, 1.0)
                 * IF(h.`n` BETWEEN 17 AND 21, 1.5, 1.0) / 100) * 100 AS SIGNED),
       0, 0, NOW(), NOW()
FROM (SELECT 0 AS `n` UNION ALL SELECT 1  UNION ALL SELECT 2  UNION ALL SELECT 3
      UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
      UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
      UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14) d
CROSS JOIN (SELECT 0 AS `n` UNION ALL SELECT 1  UNION ALL SELECT 2  UNION ALL SELECT 3
            UNION ALL SELECT 4 UNION ALL SELECT 5 UNION ALL SELECT 6 UNION ALL SELECT 7
            UNION ALL SELECT 8 UNION ALL SELECT 9 UNION ALL SELECT 10 UNION ALL SELECT 11
            UNION ALL SELECT 12 UNION ALL SELECT 13 UNION ALL SELECT 14 UNION ALL SELECT 15
            UNION ALL SELECT 16 UNION ALL SELECT 17 UNION ALL SELECT 18 UNION ALL SELECT 19
            UNION ALL SELECT 20 UNION ALL SELECT 21 UNION ALL SELECT 22) h
JOIN `t_court` c ON c.`status` = 1
JOIN `t_venue` v ON v.`id` = c.`venue_id` AND v.`status` = 1 AND v.`deleted` = 0
WHERE MAKETIME(h.`n`, 0, 0) >= v.`open_time`
  AND MAKETIME(h.`n` + 1, 0, 0) <= v.`close_time`
  -- 今天不再生成已经开始的时段，避免出现"可以预约过去时间"的错觉
  AND (d.`n` > 0 OR MAKETIME(h.`n`, 0, 0) > CURTIME());

-- ============================================================================
-- 执行后刷新 Redis（在宿主机 Git Bash 中执行）
--
-- 1) GEO：把全部场馆坐标写入附近搜索
--    docker exec fitvenue-mysql mysql -uroot -pfitvenue123 -N -B \
--      -e "SELECT id,lng,lat FROM fitvenue_venue.t_venue WHERE lng IS NOT NULL AND lat IS NOT NULL" \
--    | while IFS=$'\t' read -r id lng lat; do
--        docker exec fitvenue-redis redis-cli -a fitvenue123 --no-auth-warning \
--          GEOADD venue:geo "$lng" "$lat" "$id" >/dev/null
--      done
--
-- 2) 热门榜：给部分场馆预置周热度（真实环境由支付成功消息累加）
--    docker exec fitvenue-redis redis-cli -a fitvenue123 --no-auth-warning \
--      ZADD venue:hot:week 120 104 96 107 88 1 76 112 64 114 52 118 40 110 33 113 26 116 18 2
--
-- 3) 日历缓存：删除旧时段缓存，避免新增时段后仍读到空日历
--    docker exec fitvenue-redis redis-cli -a fitvenue123 --no-auth-warning --scan \
--      --pattern 'slot:calendar:*' | while read -r k; do
--        docker exec fitvenue-redis redis-cli -a fitvenue123 --no-auth-warning DEL "$k" >/dev/null
--      done
--
-- 4) ES（可选）：前端列表走 DB 查询，不使用 ES；如需同步全文搜索数据，
--    可在 XXL-Job 控制台触发「ES全量重建」(job id=4)，或重启 venue-service。
-- ============================================================================
