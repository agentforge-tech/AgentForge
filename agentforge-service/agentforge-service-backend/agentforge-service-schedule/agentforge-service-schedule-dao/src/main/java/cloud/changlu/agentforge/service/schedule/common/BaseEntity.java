package cloud.changlu.agentforge.service.schedule.common;

import java.io.Serializable;
import java.util.Map;

/** Common extension point retained from the original schedule module. */
public class BaseEntity implements Serializable {

    private static final long serialVersionUID = 1L;

    private Map<String, Object> params;

    public Map<String, Object> getParams() {
        return params;
    }

    public void setParams(Map<String, Object> params) {
        this.params = params;
    }
}
