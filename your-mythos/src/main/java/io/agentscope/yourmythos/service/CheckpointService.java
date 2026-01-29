package io.agentscope.yourmythos.service;

import io.agentscope.core.ReActAgent;
import io.agentscope.core.session.mysql.MysqlSession;
import io.agentscope.core.state.SimpleSessionKey;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import javax.sql.DataSource;

/**
 * 检查点服务
 * 负责Agent状态的持久化与恢复
 */
@Service
public class CheckpointService {

    @Autowired
    private DataSource dataSource;

    private MysqlSession session;

    @PostConstruct
    public void init() {
        // 使用现有数据源初始化MysqlSession
        // 自动创建 agentscope_sessions 表
        this.session = new MysqlSession(dataSource, "yourmythos", "agentscope_sessions", true);
    }

    /**
     * 保存Agent状态到持久化检查点
     * @param novelId 小说ID（作为session_id）
     * @param agent Agent实例
     */
    public void saveCheckpoint(String novelId, ReActAgent agent) {
        if (novelId == null || agent == null) return;
        agent.saveTo(session, SimpleSessionKey.of(novelId));
    }

    /**
     * 从最近的检查点恢复Agent状态
     * @param novelId 小说ID
     * @param agent Agent实例
     * @return 是否成功恢复
     */
    public boolean loadCheckpoint(String novelId, ReActAgent agent) {
        if (novelId == null || agent == null) return false;
        
        SimpleSessionKey sessionKey = SimpleSessionKey.of(novelId);
        if (session.exists(sessionKey)) {
            agent.loadFrom(session, sessionKey);
            return true;
        }
        return false;
    }

    /**
     * 删除指定小说的持久化状态
     */
    public void deleteCheckpoint(String novelId) {
        if (novelId == null) return;
        session.delete(SimpleSessionKey.of(novelId));
    }
}
