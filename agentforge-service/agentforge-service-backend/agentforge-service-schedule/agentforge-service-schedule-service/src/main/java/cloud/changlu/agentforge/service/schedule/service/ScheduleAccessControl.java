package cloud.changlu.agentforge.service.schedule.service;

import java.util.List;

/** 宿主侧的登录身份与 Agent 授权适配点。 */
public interface ScheduleAccessControl {

    boolean isAdminUser();

    String getCurrentUserId();

    List<String> listManageableAgentAids();

    void validateCanManageAgent(String aid, String noPermissionMessage);

    void validateCanManageScheduleJobByJobId(String jobId, String noPermissionMessage);
}
