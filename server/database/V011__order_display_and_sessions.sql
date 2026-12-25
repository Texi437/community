-- 保留原始外键和业务代码，普通查询优先显示中文列。
ALTER TABLE `用户账号`
  ADD COLUMN `是否设置密码` CHAR(1) GENERATED ALWAYS AS
    (IF(CHAR_LENGTH(TRIM(`密码摘要`)) > 0, '是', '否')) VIRTUAL AFTER `用户名`,
  ADD COLUMN `工作人员姓名` VARCHAR(32) NULL AFTER `昵称`;

UPDATE `用户账号` SET `工作人员姓名` = CASE `用户名`
  WHEN 'worker' THEN '周静' WHEN 'dev_staff' THEN '陈浩' END
WHERE `角色`='STAFF' AND `用户名` IN ('worker','dev_staff');

ALTER TABLE `诉求工单`
  ADD COLUMN `诉求人昵称` VARCHAR(32) NULL AFTER `工单编号`,
  ADD COLUMN `处理人姓名` VARCHAR(32) NULL AFTER `诉求人昵称`,
  ADD COLUMN `工单分类` VARCHAR(12) GENERATED ALWAYS AS
    (CASE `分类` WHEN 'ENVIRONMENT' THEN '环境卫生' WHEN 'FACILITY' THEN '设施维修'
      WHEN 'SECURITY' THEN '安全隐患' WHEN 'NOISE' THEN '噪声扰民' ELSE '其他事项' END) VIRTUAL AFTER `标题`,
  ADD COLUMN `工单状态` VARCHAR(12) GENERATED ALWAYS AS
    (CASE `状态` WHEN 'NEW' THEN '待审核' WHEN 'ASSIGNED' THEN '已派单'
      WHEN 'ACCEPTED' THEN '已接单' WHEN 'IN_PROGRESS' THEN '处理中'
      WHEN 'COMPLETED' THEN '已办结' WHEN 'REJECTED' THEN '已驳回' END) VIRTUAL AFTER `工单分类`,
  ALTER COLUMN `上报人` SET INVISIBLE, ALTER COLUMN `处理人` SET INVISIBLE,
  ALTER COLUMN `分类` SET INVISIBLE, ALTER COLUMN `状态` SET INVISIBLE;

UPDATE `诉求工单` w JOIN `用户账号` r ON r.`用户编号`=w.`上报人`
LEFT JOIN `用户账号` a ON a.`用户编号`=w.`处理人`
SET w.`诉求人昵称`=r.`昵称`, w.`处理人姓名`=COALESCE(a.`工作人员姓名`,a.`昵称`),
    w.`更新时间`=w.`更新时间`;

ALTER TABLE `登录会话`
  ADD COLUMN `最近访问` TIMESTAMP(6) NULL;

UPDATE `登录会话` SET `最近访问`=`创建时间`,
  `到期秒数`=LEAST(`到期秒数`,FLOOR(UNIX_TIMESTAMP(`创建时间`))+28800);
