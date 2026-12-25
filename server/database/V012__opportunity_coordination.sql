-- 开放时段和人数为本机示例，社区可分别维护场地及活动配置。
INSERT INTO 场地 (名称,容量,开放时间,关闭时间,允许音响,规则)
SELECT '社区自习室',24,'08:00','21:00',0,'保持安静，离开时带走随身物品'
WHERE NOT EXISTS (SELECT 1 FROM 场地 WHERE 名称='社区自习室');
INSERT INTO 场地 (名称,容量,开放时间,关闭时间,允许音响,规则)
SELECT '社区棋牌室',16,'09:00','20:00',0,'文明对弈，禁止赌博'
WHERE NOT EXISTS (SELECT 1 FROM 场地 WHERE 名称='社区棋牌室');
INSERT INTO 场地 (名称,容量,开放时间,关闭时间,允许音响,规则)
SELECT '社区广场',30,'07:00','20:00',0,'请勿使用扩音设备，保持通道畅通，按时结束'
WHERE NOT EXISTS (SELECT 1 FROM 场地 WHERE 名称='社区广场');

CREATE TABLE 场地活动配置 (
  场地名称 VARCHAR(100) NOT NULL,
  主题代码 VARCHAR(32) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  标题 VARCHAR(60) NOT NULL,
  适合人群 VARCHAR(32) NOT NULL,
  参与方式 ENUM('OPEN','GROUP','FORMAL') NOT NULL,
  建议开始 TIME NOT NULL,
  时长分钟 SMALLINT NOT NULL,
  成团人数 SMALLINT NOT NULL DEFAULT 0,
  PRIMARY KEY (场地名称,主题代码),
  FOREIGN KEY (主题代码) REFERENCES 兴趣主题(主题代码),
  CHECK (时长分钟 BETWEEN 30 AND 240),
  CHECK ((参与方式='GROUP' AND 成团人数>=2) OR (参与方式<>'GROUP' AND 成团人数=0))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

INSERT INTO 场地活动配置 VALUES
 ('社区自习室','READING','安静自习','学生','OPEN','18:30',120,0),
 ('社区阅览室','READING','自由阅读','学生 · 亲子','OPEN','15:00',60,0),
 ('社区棋牌室','MUTUAL_HELP','邻里对弈','长者','OPEN','09:00',60,0),
 ('社区广场','DANCE','广场舞','长者 · 邻里','GROUP','19:00',60,10),
 ('社区广场','FITNESS','太极晨练','长者 · 健身爱好者','GROUP','07:30',60,10),
 ('社区中心花园','FITNESS','花园健走','上班族','OPEN','18:30',60,0),
 ('社区中心花园','ENVIRONMENT','花园清洁','志愿者','FORMAL','09:00',60,0),
 ('社区活动室','VOLUNTEERING','助老服务','志愿者','FORMAL','10:00',60,0),
 ('社区活动室','MUTUAL_HELP','邻里互助','全体居民','FORMAL','15:00',60,0);

CREATE TABLE 机会响应 (
  机会编号 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  用户编号 BIGINT NOT NULL,
  状态 ENUM('INTERESTED','CONFIRMED','WITHDRAWN') NOT NULL,
  更新时间 TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  PRIMARY KEY (机会编号,用户编号),
  KEY 我的响应 (用户编号,状态,更新时间),
  FOREIGN KEY (用户编号) REFERENCES 用户账号(用户编号),
  FOREIGN KEY (机会编号) REFERENCES 活动机会(机会编号)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE 场地使用记录 (
  机会编号 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
  场地编号 BIGINT NOT NULL,
  开始时间 TIMESTAMP(6) NOT NULL,
  结束时间 TIMESTAMP(6) NOT NULL,
  达标时间 TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  达标人数 INT NOT NULL,
  人数上限 INT NOT NULL,
  使用规定 VARCHAR(1000) NOT NULL,
  负责人 BIGINT NULL,
  状态 ENUM('已协调','已取消') NOT NULL DEFAULT '已协调',
  KEY 场地时段 (场地编号,状态,开始时间,结束时间),
  FOREIGN KEY (机会编号) REFERENCES 活动机会(机会编号),
  FOREIGN KEY (负责人) REFERENCES 用户账号(用户编号),
  FOREIGN KEY (场地编号) REFERENCES 场地(场地编号)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE 机会通知 (
  通知编号 BIGINT PRIMARY KEY AUTO_INCREMENT,
  机会编号 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
  用户编号 BIGINT NOT NULL,
  内容 VARCHAR(150) NOT NULL,
  创建时间 TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  已读 BOOLEAN NOT NULL DEFAULT FALSE,
  KEY 用户通知 (用户编号,已读,创建时间),
  FOREIGN KEY (机会编号,用户编号) REFERENCES 机会响应(机会编号,用户编号)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE 工单活动关联 (
  工单编号 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin PRIMARY KEY,
  机会编号 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
  活动编号 CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NULL,
  经办人 BIGINT NOT NULL,
  关联时间 TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  FOREIGN KEY (工单编号) REFERENCES 诉求工单(工单编号),
  FOREIGN KEY (机会编号) REFERENCES 场地使用记录(机会编号),
  FOREIGN KEY (活动编号) REFERENCES 社区活动(活动编号),
  FOREIGN KEY (经办人) REFERENCES 用户账号(用户编号),
  CHECK ((机会编号 IS NULL) <> (活动编号 IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
