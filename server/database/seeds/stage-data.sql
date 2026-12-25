-- 数据从原前端初始记录迁入，仅由 import-stage-data.ps1 在同一事务中执行。
-- 不建表、不清表、不重置已有账号。时间为本次阶段数据快照，不随App启动重置。
SET @resident=(SELECT `用户编号` FROM `用户账号` WHERE `用户名`='resident');
SET @neighbor=(SELECT `用户编号` FROM `用户账号` WHERE `用户名`='neighbor');
SET @worker=(SELECT `用户编号` FROM `用户账号` WHERE `用户名`='worker');
SET @admin=(SELECT `用户编号` FROM `用户账号` WHERE `用户名`='admin');
SET @authorized=(SELECT `用户编号` FROM `用户账号` WHERE `用户名`='authorized');
INSERT INTO `资料授权` (`用户编号`,`权限代码`,`授权人`) VALUES (@authorized,'RESIDENT_PROFILE_READ',@admin);
INSERT INTO `场地` (`名称`,`容量`,`开放时间`,`关闭时间`,`允许音响`,`规则`) VALUES ('社区中心花园',30,'08:00','21:00',0,'最多30人，音响使用需协调');
SET @garden=LAST_INSERT_ID();
INSERT INTO `场地` (`名称`,`容量`,`开放时间`,`关闭时间`,`允许音响`,`规则`) VALUES ('社区阅览室',20,'08:00','21:00',0,'最多20人，保持安静');
SET @library=LAST_INSERT_ID();
INSERT INTO `场地` (`名称`,`容量`,`开放时间`,`关闭时间`,`允许音响`,`规则`) VALUES ('社区活动室',40,'08:00','21:00',1,'最多40人，可使用音响');
SET @hall=LAST_INSERT_ID();
SET @order='cefa0000-0000-4000-8000-000000000010';
UPDATE `用户账号` SET `工作人员姓名`='周静' WHERE `用户编号`=@worker AND `角色`='STAFF';
INSERT INTO `诉求工单` (`工单编号`,`上报人`,`诉求人昵称`,`请求编号`,`处理人`,`处理人姓名`,`标题`,`分类`,`位置`,`描述`,`状态`,`版本`,`创建时间`,`更新时间`) VALUES (@order,@resident,(SELECT `昵称` FROM `用户账号` WHERE `用户编号`=@resident),@order,@worker,'周静','楼道照明损坏','FACILITY','3号楼公共楼道','公共楼道照明损坏，夜间经过不便，希望安排检修。','IN_PROGRESS',3,'2026-11-27 09:00','2026-11-27 12:00');
INSERT INTO `工单日志` (`工单编号`,`操作人`,`操作角色`,`操作`,`原状态`,`新状态`,`备注`,`创建时间`) VALUES
(@order,@resident,'RESIDENT','CREATE',NULL,'NEW','等待处理','2026-11-27 09:00'),
(@order,@admin,'ADMIN','ASSIGN','NEW','ASSIGNED','已安排网格员','2026-11-27 10:00'),
(@order,@worker,'STAFF','ACCEPT','ASSIGNED','ACCEPTED','','2026-11-27 11:00'),
(@order,@worker,'STAFF','START','ACCEPTED','IN_PROGRESS','正在联系维修人员','2026-11-27 12:00');
INSERT INTO `社区活动` (`活动编号`,`发起人`,`请求编号`,`主题代码`,`标题`,`描述`,`场地编号`,`开始时间`,`结束时间`,`容量`,`使用音响`,`状态`,`审核方式`,`审核原因`,`审核时间`) VALUES
('cefa0000-0000-4000-8000-000000000001',@resident,'cefa0000-0000-4000-8000-000000000001','VOLUNTEERING','周末社区清洁日','和邻居一起参加志愿服务，请按时到场，自备饮用水。',@garden,'2026-12-01 09:00','2026-12-01 10:00',30,0,'PUBLISHED','AUTO','[]','2026-11-28 09:00'),
('cefa0000-0000-4000-8000-000000000002',@resident,'cefa0000-0000-4000-8000-000000000002','READING','邻里共读一小时','和邻居一起参加阅读交流，请按时到场，自备饮用水。',@library,'2026-12-01 10:00','2026-12-01 11:00',20,0,'PUBLISHED','AUTO','[]','2026-11-28 09:00'),
('cefa0000-0000-4000-8000-000000000003',@resident,'cefa0000-0000-4000-8000-000000000003','FITNESS','一起舒展，轻松运动','和邻居一起参加文体健身，请按时到场，自备饮用水。',@hall,'2026-12-02 09:00','2026-12-02 10:00',20,0,'PUBLISHED','AUTO','[]','2026-11-28 09:00'),
('cefa0000-0000-4000-8000-000000000004',@resident,'cefa0000-0000-4000-8000-000000000004','DANCE','邻里舞蹈小聚','和邻居一起参加文艺舞蹈，请按时到场，自备饮用水。',@garden,'2026-12-03 18:00','2026-12-03 19:00',15,1,'PENDING_REVIEW',NULL,'["SPEAKER"]',NULL),
('cefa0000-0000-4000-8000-000000000005',@resident,'cefa0000-0000-4000-8000-000000000005','READING','社区读书分享','和邻居一起参加阅读交流，请按时到场，自备饮用水。',@library,'2026-11-27 10:00','2026-11-27 11:00',20,0,'PUBLISHED','AUTO','[]','2026-11-26 09:00');
INSERT INTO `活动报名` (`活动编号`,`用户编号`,`状态`) VALUES ('cefa0000-0000-4000-8000-000000000001',@neighbor,'CONFIRMED');
INSERT INTO `用户兴趣` (`用户编号`,`主题代码`,`强度`) VALUES (@resident,'VOLUNTEERING',4),(@resident,'READING',3);
-- 机会人数不迁入原前端虚构常量，继续由后端按真实记录聚合计算。
