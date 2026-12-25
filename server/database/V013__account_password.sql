-- 只变更字段定义，已有账号由本机迁移步骤单独核验。
ALTER TABLE `用户账号`
  DROP COLUMN `是否设置密码`,
  CHANGE COLUMN `密码摘要` `密码` VARCHAR(100) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_bin NOT NULL,
  ADD COLUMN `是否设置密码` CHAR(1) GENERATED ALWAYS AS
    (IF(CHAR_LENGTH(TRIM(`密码`)) > 0, '是', '否')) VIRTUAL AFTER `用户名`;
