CREATE TABLE `工单模型版本` (
    `记录编号` BIGINT AUTO_INCREMENT PRIMARY KEY,
    `版本号` VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `上个版本` VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    `操作` VARCHAR(16) NOT NULL,
    `已启用` BOOLEAN NOT NULL,
    `审核数` INT NOT NULL,
    `样本指纹` CHAR(64) CHARACTER SET ascii NOT NULL,
    `评估` JSON,
    `模型快照` JSON,
    `操作人` BIGINT,
    `创建时间` TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    KEY `查询启用版本` (`已启用`,`记录编号`),
    KEY `查询模型快照` (`版本号`,`已启用`),
    CONSTRAINT `版本操作范围` CHECK (`操作` IN ('INDEX','TRAIN','ROLLBACK','INVALIDATE'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
