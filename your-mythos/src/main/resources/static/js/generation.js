// 获取URL参数
function getUrlParameter(name) {
    const urlParams = new URLSearchParams(window.location.search);
    return urlParams.get(name);
}

function getNovelIdFromPath() {
    const path = window.location.pathname;
    const match = path.match(/\/novels\/([^\/]+)\/generate/);
    return match ? match[1] : null;
}

let ws = null; // deprecated (WebSocket 已下线，保留变量避免旧代码片段报错)
let novelId = null;
let sessionId = null;
let novelEventSource = null; // 新小说流程 SSE 连接（/api/novel/stream）
let lastRequiredInputType = null; // 来自 INPUT_REQUIRED
let lastRequiredOptions = null;
let isLiveMode = false;
let accumulatedText = ''; // 小说内容
let accumulatedSystemText = ''; // 系统信息（已废弃，改用规划信息流）
let currentChapter = 0;
let currentWords = 0;
let totalChapters = 0;
let totalWords = 0;
let displaySpeed = 50; // 显示速度（毫秒/字符）
let displayQueue = []; // 显示队列（小说内容）
let systemDisplayQueue = []; // 系统信息显示队列
let isDisplaying = false; // 是否正在显示
let pauseDisplay = false; // 暂停显示
let isAgentPaused = false; // Agent是否处于暂停状态
let themeModal = null;
let planningEventSource = null; // 规划信息 SSE 连接
let contentScrollLocked = false; // 内容滚动是否锁定
let contentHistory = []; // 内容历史记录
let currentHistoryIndex = -1; // 当前历史索引

// 页面加载
window.onload = function() {
    novelId = getNovelIdFromPath();
    if (!novelId) {
        novelId = getUrlParameter('novelId');
    }
    
    console.log('页面加载，novelId:', novelId);
    
    if (novelId) {
        loadNovelInfo();
        loadThemes();
        // 连接规划信息流（即使没有开始生成，也可以显示已有的规划信息）
        connectPlanningStream();
        // 尝试从历史数据中恢复规划（即使没有运行中的游戏）
        loadNovelHistory('STORAGE').catch(err => {
            console.warn('加载历史数据失败:', err);
        });
    } else {
        console.warn('未找到 novelId，无法连接规划流');
    }

    themeModal = new bootstrap.Modal(document.getElementById('themeModal'));
};

// 加载母题列表
async function loadThemes() {
    try {
        const response = await fetch(`/api/metadata/${novelId}/themes`);
        if (response.ok) {
            const themes = await response.json();
            const container = document.getElementById('themeList');
            if (themes.length === 0) {
                container.innerHTML = '<div class="text-center text-muted py-3"><p class="mb-0">暂无母题，点击“添加新母题”开始定义</p></div>';
                return;
            }
            
            container.innerHTML = themes.map(t => `
                <div class="list-group-item">
                    <div class="d-flex justify-content-between align-items-center">
                        <h6 class="mb-1">
                            ${escapeHtml(t.theme)} 
                            ${t.scope === 'GLOBAL' ? 
                                '<span class="badge bg-info">全文</span>' : 
                                `<span class="badge bg-warning">第${t.chapterNumber}章</span>`}
                            ${t.isApplied ? '<span class="badge bg-success">已应用</span>' : ''}
                        </h6>
                        <div class="btn-group">
                            ${!t.isApplied ? `
                                <button class="btn btn-sm btn-outline-primary" onclick="editTheme('${t.id}')">修改</button>
                                <button class="btn btn-sm btn-outline-danger" onclick="deleteTheme('${t.id}')">删除</button>
                            ` : ''}
                        </div>
                    </div>
                    <div class="small text-muted mb-1"><strong>核心问题：</strong>${escapeHtml(t.coreQuestion)}</div>
                    ${t.themeDescription ? `<div class="small text-muted text-truncate"><strong>描述：</strong>${escapeHtml(t.themeDescription)}</div>` : ''}
                </div>
            `).join('');
        }
    } catch (error) {
        console.error('加载母题失败:', error);
    }
}

// 显示添加母题弹窗
function showAddThemeModal() {
    document.getElementById('themeModalTitle').textContent = '添加新母题';
    document.getElementById('themeForm').reset();
    document.getElementById('themeId').value = '';
    document.getElementById('themeScope').value = 'GLOBAL';
    document.getElementById('themeChapterNumber').value = currentChapter || 1;
    toggleChapterInput();
    themeModal.show();
}

// 切换章节输入框显示
function toggleChapterInput() {
    const scope = document.getElementById('themeScope').value;
    document.getElementById('chapterInputContainer').style.display = scope === 'CHAPTER' ? 'block' : 'none';
}

// 编辑母题
async function editTheme(id) {
    try {
        const response = await fetch(`/api/metadata/${novelId}/themes`);
        const themes = await response.json();
        const theme = themes.find(t => t.id === id);
        if (theme) {
            document.getElementById('themeModalTitle').textContent = '修改母题';
            document.getElementById('themeId').value = theme.id;
            document.getElementById('themeName').value = theme.theme;
            document.getElementById('themeQuestion').value = theme.coreQuestion;
            document.getElementById('themeDescription').value = theme.themeDescription || '';
            document.getElementById('themeScope').value = theme.scope;
            document.getElementById('themeChapterNumber').value = theme.chapterNumber || currentChapter || 1;
            toggleChapterInput();
            themeModal.show();
        }
    } catch (error) {
        console.error('获取母题详情失败:', error);
    }
}

// 保存母题
async function saveTheme() {
    const id = document.getElementById('themeId').value;
    const themeData = {
        theme: document.getElementById('themeName').value,
        coreQuestion: document.getElementById('themeQuestion').value,
        themeDescription: document.getElementById('themeDescription').value,
        scope: document.getElementById('themeScope').value,
        chapterNumber: document.getElementById('themeScope').value === 'CHAPTER' ? 
            parseInt(document.getElementById('themeChapterNumber').value) : null
    };

    if (!themeData.theme || !themeData.coreQuestion) {
        alert('请填写核心母题和核心问题');
        return;
    }

    try {
        const url = id ? `/api/metadata/themes/${id}` : `/api/metadata/${novelId}/themes`;
        const method = id ? 'PUT' : 'POST';
        
        const response = await fetch(url, {
            method: method,
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify(themeData)
        });

        if (response.ok) {
            themeModal.hide();
            loadThemes();
        } else {
            const error = await response.text();
            alert('保存失败: ' + error);
        }
    } catch (error) {
        console.error('保存母题失败:', error);
        alert('保存错误');
    }
}

// 删除母题
async function deleteTheme(id) {
    if (!confirm('确定要删除这个母题吗？')) return;

    try {
        const response = await fetch(`/api/metadata/themes/${id}`, {
            method: 'DELETE'
        });

        if (response.ok) {
            loadThemes();
        } else {
            const error = await response.text();
            alert('删除失败: ' + error);
        }
    } catch (error) {
        console.error('删除母题失败:', error);
    }
}

// AI生成母题字段
async function generateThemeField(field) {
    const btn = event.target;
    const originalText = btn.textContent;
    btn.disabled = true;
    btn.textContent = '生成中...';

    try {
        const response = await fetch(`/api/metadata/${novelId}/generate`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({ field: 'theme' })
        });

        if (response.ok) {
            const data = await response.json();
            // 解析生成的母题内容。假设AI返回的是包含母题、问题、描述的结构化文本
            const value = data.value;
            
            // 简单解析逻辑，实际可能需要更复杂的解析
            if (field === 'theme') {
                const match = value.match(/母题[：:](.*?)(?=\n|$)/) || value.match(/1\.(.*?)(?=\n|$)/);
                if (match) document.getElementById('themeName').value = match[1].trim();
                else document.getElementById('themeName').value = value.split('\n')[0].replace(/^[1\d\.\s*]+/, '').trim();
            } else if (field === 'question') {
                const match = value.match(/问题[：:](.*?)(?=\n|$)/) || value.match(/2\.(.*?)(?=\n|$)/);
                if (match) document.getElementById('themeQuestion').value = match[1].trim();
                else document.getElementById('themeQuestion').value = value.split('\n')[1] || '';
            } else if (field === 'description') {
                const match = value.match(/描述[：:](.*?)(?=\n|$)/) || value.match(/3\.(.*?)(?=\n|$)/);
                if (match) document.getElementById('themeDescription').value = match[1].trim();
                else document.getElementById('themeDescription').value = value.split('\n').slice(2).join('\n').trim();
            }
        }
    } catch (error) {
        console.error('AI生成失败:', error);
    } finally {
        btn.disabled = false;
        btn.textContent = originalText;
    }
}

// 加载小说信息
async function loadNovelInfo() {
    try {
        const response = await fetch(`/api/novels/${novelId}`);
        if (response.ok) {
            const novel = await response.json();
            document.getElementById('novelTitle').textContent = novel.title || '未知小说';
            
            // 初始化统计信息
            totalChapters = novel.totalChapters || 0;
            totalWords = novel.totalWords || 0;
            updateStatistics();
        }
    } catch (error) {
        console.error('加载小说信息失败:', error);
    }
}

// 更新统计信息显示
function updateStatistics() {
    document.getElementById('currentChapter').textContent = currentChapter;
    document.getElementById('currentWords').textContent = formatNumber(currentWords);
    document.getElementById('totalChapters').textContent = totalChapters;
    document.getElementById('totalWords').textContent = formatNumber(totalWords);
}

// 格式化数字（添加千分位）
function formatNumber(num) {
    return num.toString().replace(/\B(?=(\d{3})+(?!\d))/g, ',');
}

// 计算字数（中文字符和英文单词）
function countWords(text) {
    if (!text) return 0;
    // 中文字符数
    const chineseChars = (text.match(/[\u4e00-\u9fa5]/g) || []).length;
    // 英文单词数（按空格分隔）
    const englishWords = text.trim().split(/\s+/).filter(w => /[a-zA-Z]/.test(w)).length;
    // 总字数 = 中文字符数 + 英文单词数
    return chineseChars + englishWords;
}

// 开始生成
async function startGeneration() {
    // 使用默认值，因为生成参数输入框已被移除
    const targetChapters = 1;
    const wordsPerChapter = 2000;
    
    if (!novelId) {
        alert('小说ID缺失，请返回列表重新进入');
        return;
    }
    
    // 新架构：SSE + /input（不再走 WebSocket 与 /api/novels/{id}/generate）
    updateStatistics();
    updateCurrentStep('正在加载历史数据...');
    
    // Load history first (STORAGE = full history), then connect live stream
    // This will restore planning content, chat messages, and novel content
    const hasHistory = await loadNovelHistory('STORAGE');

    // 禁用生成规划按钮，因为它正在生成
    const generateBtn = document.getElementById('generatePlanningBtn');
    if (generateBtn) generateBtn.disabled = true;
    
    // Only reset/clear if no history was loaded (new flow)
    if (!hasHistory) {
        // 重置统计信息（仅在新流程时）
        currentChapter = totalChapters + 1;
        currentWords = 0;
        accumulatedText = '';
        accumulatedSystemText = '';
        systemDisplayQueue = [];
        
        // 清空规划信息区域（仅在新流程时）
        const planningContent = document.getElementById('planningContent');
        if (planningContent) {
            planningContent.innerHTML = '<div class="no-planning"><i class="bi bi-lightbulb" style="font-size: 3rem; opacity: 0.3;"></i><p class="mt-3">等待生成规划...</p></div>';
        }
    }
    
    updateCurrentStep('正在连接生成服务（SSE）...');
    connectNovelStream();
    connectPlanningStream(); // 规划信息仍沿用原 SSE（如后续也迁移，可再替换）

    const btns = ['sendMessageBtn'];
    btns.forEach(id => {
        const btn = document.getElementById(id);
        if (btn) btn.disabled = false;
    });
    // 暂停/恢复（旧 WS）已下线：按钮保持不可用
    updatePauseResumeButton(false);
    const pauseResumeBtn = document.getElementById('pauseResumeBtn');
    if (pauseResumeBtn) pauseResumeBtn.disabled = true;

    // 为输入框添加快捷键
    const input = document.getElementById('userMessageInput');
    if (input) {
        input.addEventListener('keydown', function(e) {
            if (e.key === 'Enter' && !e.shiftKey) {
                e.preventDefault();
                sendUserMessage();
            }
        });
    }

    // 显示生成指示器
    document.getElementById('generationIndicator').style.display = 'block';
    document.getElementById('generationIndicator').classList.add('generating');
}

/**
 * Load event history for replay (on page refresh).
 * Supports window-specific filtering: INTERACTION, PLANNING, CONTENT, or STORAGE (full).
 */
async function loadNovelHistory(windowType = 'STORAGE') {
    if (!novelId) {
        console.warn('无法加载历史：novelId 为空');
        return false;
    }
    
    try {
        const url = windowType === 'STORAGE' 
            ? `/api/novel/replay?novelId=${encodeURIComponent(novelId)}`
            : `/api/novel/replay/${windowType}?novelId=${encodeURIComponent(novelId)}`;
        const response = await fetch(url);
        if (!response.ok) {
            if (response.status === 404) {
                console.log('无历史数据，开始新流程');
                return false; // Return false to indicate no history
            }
            throw new Error(`加载历史失败: ${response.status}`);
        }
        const history = await response.json();
        if (history && history.length > 0) {
            console.log(`加载历史数据 (${windowType}):`, history.length, '条事件');
            // Replay events in order
            history.forEach(event => {
                handleNovelEvent(event);
            });
            return true; // Return true to indicate history was loaded
        }
        return false; // No history
    } catch (error) {
        console.warn('加载历史数据失败:', error);
        return false;
    }
}

function connectNovelStream() {
    if (!novelId) {
        console.warn('无法连接 novel SSE：novelId 为空');
        return;
    }
    if (novelEventSource) {
        novelEventSource.close();
        novelEventSource = null;
    }

    // Use GET /stream?start=true to explicitly start the game
    // GET /stream without start=true only connects to existing stream without starting new game
    const url = `/api/novel/stream?novelId=${encodeURIComponent(novelId)}&start=true`;
    console.log('启动 novel 流程并连接 SSE:', url);
    novelEventSource = new EventSource(url);

    novelEventSource.onopen = function() {
        console.log('novel SSE 已连接');
        updateCurrentStep('已连接，等待事件...');
    };

    novelEventSource.onerror = function(err) {
        console.error('novel SSE 错误:', err);
        updateCurrentStep('SSE 连接错误');
    };

    // 通用消息（若服务器未指定 event 名称时）
    novelEventSource.onmessage = function(event) {
        try {
            const data = JSON.parse(event.data);
            handleNovelEvent(data);
        } catch (e) {
            console.warn('解析 novel SSE 失败:', e, event.data);
        }
    };

    // 兼容：按 event 名称订阅
    const eventNames = [
        'system_message',
        'phase_change',
        'content_draft',
        'content_confirmed',
        'input_required',
        'user_input_received',
        'extraction_result',
        'summary',
        'suggestions',
        'plan_change',
        'error'
    ];
    eventNames.forEach(name => {
        novelEventSource.addEventListener(name, function(ev) {
            try {
                console.log(`收到SSE事件 [${name}]:`, ev.data.substring(0, 200));
                const data = JSON.parse(ev.data);
                handleNovelEvent(data);
            } catch (e) {
                console.warn(`解析 ${name} 失败:`, e, ev.data);
            }
        });
    });
}

function handleNovelEvent(evt) {
    if (!evt || !evt.type) {
        console.warn('无效的事件对象:', evt);
        return;
    }
    const type = evt.type;
    const data = evt.data || {};

    if (type === 'SYSTEM_MESSAGE') {
        appendSystemMessageToChat(data.message || '');
        return;
    }
    if (type === 'PHASE_CHANGE') {
        updateCurrentStep(`阶段：${data.phase || ''}`);
        appendSystemMessageToChat(`阶段切换：${data.phase || ''}`);
        return;
    }
    if (type === 'CONTENT_DRAFT') {
        // 显示草稿内容到小说内容栏
        console.log('收到 CONTENT_DRAFT 事件:', data);
        currentChapter = data.chapterNumber || currentChapter;
        const title = data.title || '';
        const text = data.text || '';
        console.log('草稿内容 - title:', title, ', text长度:', text.length);
        if (title) appendChapterTitle(title);
        if (text) {
            accumulatedText = text;
            // 直接显示内容，不使用逐字动画（避免延迟）
            displayContentImmediate(text);
            currentWords = countWords(accumulatedText);
            updateStatistics();
        } else {
            console.warn('CONTENT_DRAFT 没有文本内容');
        }
        updateCurrentStep('已生成草稿，等待确认...');
        return;
    }
    if (type === 'CONTENT_CONFIRMED') {
        // 如果有内容数据，显示它（用于恢复场景）
        const text = data.text || '';
        if (text && text.length > 0) {
            accumulatedText = text;
            displayContentImmediate(text);
            currentWords = countWords(accumulatedText);
            updateStatistics();
        }
        // 将当前/最后一条内容历史标记为已接受
        if (contentHistory.length > 0) {
            contentHistory[contentHistory.length - 1].status = 'accepted';
        }
        appendSystemMessageToChat('草稿已确认。');
        updateCurrentStep('草稿已确认');
        return;
    }
    if (type === 'INPUT_REQUIRED') {
        lastRequiredInputType = data.inputType || null;
        lastRequiredOptions = data.options || null;
        const prompt = data.prompt || '需要输入';
        appendInputRequiredToChat(lastRequiredInputType, prompt, lastRequiredOptions);
        updateCurrentStep('等待用户输入...');
        return;
    }
    if (type === 'USER_INPUT_RECEIVED') {
        const inputType = data.inputType || '';
        appendSystemMessageToChat(`已收到输入：${inputType}`);
        
        // If plan was confirmed, update planning display status
        if (inputType === 'CONFIRM_PLAN') {
            const planningContent = document.getElementById('planningContent');
            if (planningContent) {
                // Find the plan state badge and update it
                const stateBadge = planningContent.querySelector('.plan-state-badge');
                if (stateBadge) {
                    stateBadge.textContent = '执行中';
                    stateBadge.className = 'plan-state-badge approved';
                }
        // 执行构思功能已移至交互对话中
            }
        }
        return;
    }
    if (type === 'EXTRACTION_RESULT') {
        appendSystemMessageToChat(`实体入库：新增人物 ${data.createdCharacters || 0}，新增地点 ${data.createdLocations || 0}`);
        return;
    }
    if (type === 'SUMMARY') {
        if (data.summary) appendSystemMessageToChat(`本章总结：${data.summary}`);
        return;
    }
    if (type === 'SUGGESTIONS') {
        if (data.nextPlotSuggestions) {
            appendSystemMessageToChat(`后续建议：${JSON.stringify(data.nextPlotSuggestions)}`);
        }
        return;
    }
    if (type === 'PLAN_CHANGE') {
        // 规划变化：更新规划显示区域
        const planData = data.plan || data;
        if (planData && typeof planData === 'object') {
            console.log('更新规划显示:', planData);
            // 保存当前规划到全局变量，供其他函数使用
            window.currentPlan = planData;
            updatePlanningDisplay(planData);
        } else {
            console.warn('PLAN_CHANGE 事件数据格式不正确，期望对象但得到:', typeof planData, data);
        }
        return;
    }
    if (type === 'ERROR') {
        appendSystemMessageToChat(`错误：${data.message || ''}`);
        return;
    }
}

async function submitNovelInput(inputType, content) {
    const resp = await fetch('/api/novel/input', {
        method: 'POST',
        headers: {'Content-Type': 'application/json'},
        body: JSON.stringify({
            inputType, 
            content,
            novelId: novelId || 'default'
        })
    });
    if (!resp.ok) {
        const data = await resp.json().catch(() => ({}));
        const errorMsg = data.error || '提交输入失败';
        
        // If the error suggests restarting, try to restart the game
        if (errorMsg.includes('restart') || errorMsg.includes('No pending input')) {
            console.log('Game may need to be restarted, attempting to restart...');
            try {
                // Try to restart the game by calling the stream endpoint with start=true
                const startResp = await fetch(`/api/novel/stream?novelId=${encodeURIComponent(novelId || 'default')}&start=true`, {
                    method: 'GET'
                });
                
                if (startResp.ok) {
                    // Wait a bit for the game to start and potentially wait for input
                    await new Promise(resolve => setTimeout(resolve, 1000));
                    
                    // Try submitting the input again
                    const retryResp = await fetch('/api/novel/input', {
                        method: 'POST',
                        headers: {'Content-Type': 'application/json'},
                        body: JSON.stringify({
                            inputType, 
                            content,
                            novelId: novelId || 'default'
                        })
                    });
                    
                    if (retryResp.ok) {
                        return await retryResp.json().catch(() => ({}));
                    } else {
                        const retryData = await retryResp.json().catch(() => ({}));
                        throw new Error(retryData.error || '提交输入失败（重试后）');
                    }
                } else {
                    throw new Error(errorMsg + ' (无法重启游戏)');
                }
            } catch (restartError) {
                throw new Error(errorMsg + ' (重启失败: ' + restartError.message + ')');
            }
        } else {
            throw new Error(errorMsg);
        }
    }
    return await resp.json().catch(() => ({}));
}

function appendSystemMessageToChat(text) {
    if (!text) return;
    const container = document.getElementById('chatMessages');
    if (!container) return;
    // 清空占位
    if (container.querySelector('.text-center.text-muted')) container.innerHTML = '';
    const div = document.createElement('div');
    div.className = 'chat-message assistant';
    div.innerHTML = `
        <div class="chat-message-time">SYSTEM</div>
        <div class="chat-message-content text-center text-muted" style="font-weight: 600;">${escapeHtml(text)}</div>
    `;
    container.appendChild(div);
    container.scrollTop = container.scrollHeight;
}

function appendInputRequiredToChat(inputType, prompt, options) {
    const container = document.getElementById('chatMessages');
    if (!container) return;
    if (container.querySelector('.text-center.text-muted')) container.innerHTML = '';

    const optArr = Array.isArray(options) ? options : [];
    const btnHtml = optArr.length
        ? optArr.map(o => `<button class="btn btn-sm btn-primary me-2 mb-2" data-opt="${escapeHtml(o)}">${escapeHtml(o)}</button>`).join('')
        : '';

    const div = document.createElement('div');
    div.className = 'chat-message assistant';
    div.setAttribute('data-input-required', 'true'); // 标记这是一个输入要求消息
    div.innerHTML = `
        <div class="chat-message-time">${escapeHtml(inputType || 'INPUT')}</div>
        <div class="chat-message-content">
            <div class="mb-2">${escapeHtml(prompt || '')}</div>
            <div class="d-flex flex-wrap">${btnHtml}</div>
            ${optArr.length ? '' : '<div class="text-muted small">请在下方输入框输入内容后点击发送</div>'}
        </div>
    `;

    div.querySelectorAll('button[data-opt]').forEach(btn => {
        btn.addEventListener('click', async () => {
            const opt = btn.getAttribute('data-opt');
            const buttonContainer = div.querySelector('.d-flex.flex-wrap');
            
            // 禁用所有按钮并置灰
            if (buttonContainer) {
                buttonContainer.querySelectorAll('button').forEach(b => {
                    b.disabled = true;
                    b.classList.remove('btn-primary');
                    b.classList.add('btn-secondary');
                    b.style.opacity = '0.6';
                    b.style.cursor = 'not-allowed';
                });
            }
            
            // 添加系统消息显示用户的选择
            appendSystemMessageToChat(`已选择：${opt}`);
            
            try {
                await submitNovelInput(inputType, opt);
            } catch (e) {
                alert(e.message || '提交失败');
                // 如果提交失败，恢复按钮状态
                if (buttonContainer) {
                    buttonContainer.querySelectorAll('button').forEach(b => {
                        b.disabled = false;
                        b.classList.remove('btn-secondary');
                        b.classList.add('btn-primary');
                        b.style.opacity = '1';
                        b.style.cursor = 'pointer';
                    });
                }
            }
        });
    });

    container.appendChild(div);
    container.scrollTop = container.scrollHeight;
}

// 连接规划信息 SSE 流
function connectPlanningStream() {
    if (!novelId) {
        console.warn('无法连接规划流：novelId 为空');
        return;
    }
    
    // 关闭之前的连接
    if (planningEventSource) {
        planningEventSource.close();
        planningEventSource = null;
    }
    
    const planningUrl = `/api/novels/${novelId}/planning/stream`;
    console.log('连接规划流:', planningUrl);
    planningEventSource = new EventSource(planningUrl);
    
    planningEventSource.onopen = function() {
        console.log('规划流连接已打开');
    };
    
    planningEventSource.onmessage = function(event) {
        try {
            const plan = JSON.parse(event.data);
            updatePlanningDisplay(plan);
        } catch (error) {
            console.error('解析规划信息失败:', error, '原始数据:', event.data);
        }
    };
    
    // 初始加载时检查是否有规划
    fetch(`/api/novels/${novelId}/planning`, {
        headers: {
            'Accept': 'application/json'
        }
    })
        .then(response => {
            if (!response.ok) {
                throw new Error(`HTTP error! status: ${response.status}`);
            }
            return response.json();
        })
        .then(plan => {
            updatePlanningDisplay(plan);
        })
        .catch(error => {
            console.error('获取初始规划信息失败:', error);
        });
    
    planningEventSource.onerror = function(error) {
        console.error('规划信息流错误:', error);
        console.error('规划流 URL:', planningUrl);
        console.error('规划流状态:', planningEventSource.readyState);
        // 如果连接关闭，尝试重新连接
        if (planningEventSource.readyState === EventSource.CLOSED) {
            setTimeout(() => {
                if (novelId) {
                    console.log('尝试重新连接规划流...');
                    connectPlanningStream();
                }
            }, 3000);
        }
    };
}

// 更新规划信息显示（PlanNotebook 结构化信息）
function updatePlanningDisplay(plan) {
    const planningContent = document.getElementById('planningContent');
    if (!planningContent) return;
    
    // 如果没有计划信息
    if (!plan || !plan.name) {
        planningContent.innerHTML = `
            <div class="no-planning">
                <i class="bi bi-lightbulb" style="font-size: 3rem; opacity: 0.3;"></i>
                <p class="mt-3">等待生成规划...</p>
            </div>
        `;
        document.getElementById('generatePlanningBtn').disabled = false; // 启用生成规划按钮
        return;
    }
    document.getElementById('generatePlanningBtn').disabled = true; // 有规划时禁用生成规划按钮    
    // 执行构思功能已移至交互对话中，通过确认规划来执行
    
    // 构建计划信息 HTML
    const subtasks = plan.subtasks || [];
    let subtasksHtml = '';
    
    if (subtasks.length > 0) {
        // 找到第一个未执行的subtask索引
        let firstPendingIndex = -1;
        for (let i = 0; i < subtasks.length; i++) {
            const state = subtasks[i].state || 'todo';
            if (state !== 'done' && state !== 'abandoned') {
                firstPendingIndex = i;
                break;
            }
        }
        
        // 在第一个subtask之前添加插入按钮
        subtasksHtml += `
            <div class="subtask-insert-zone" onclick="openAddSubtaskModalAtIndex(0)" style="margin-bottom: 0.5rem;">
                <div class="subtask-insert-btn" style="padding: 0.5rem; text-align: center; border: 1px dashed #9ca3af; border-radius: 4px; cursor: pointer; color: #6b7280; background: #f9fafb;">
                    + 在此处插入子任务
                </div>
            </div>
        `;
        
        subtasks.forEach((subtask, index) => {
            const stateIcon = getStateIcon(subtask.state);
            const stateClass = subtask.state || 'todo';
            const isPending = index === firstPendingIndex && (subtask.state === 'todo' || !subtask.state);
            const canExecute = isPending || (subtask.state === 'todo' && index === firstPendingIndex);
            
            // 子任务字段：name(内容概括), description(内容预期), detailedContent(具体内容), expectedWordCount(预期字数)
            // 布局：第一行（序号、状态、标题、按钮），第二行及以下（内容详情）
            const hasDetails = subtask.description || subtask.detailedContent || subtask.expectedWordCount || subtask.outcome;
            subtasksHtml += `
                <div class="subtask-item ${isPending ? 'subtask-pending' : ''}" data-index="${index}" onclick="openEditSubtaskModal(${index})" style="cursor: pointer;" title="点击编辑">
                    <div class="subtask-header">
                        <div class="subtask-index">${index}</div>
                        <div class="subtask-icon ${stateClass}">${stateIcon}</div>
                        <div class="subtask-name">${escapeHtml(subtask.name || '')}</div>
                        <div class="subtask-actions">
                            ${subtask.state !== 'done' && subtask.state !== 'abandoned' ? `
                                <button class="subtask-btn" onclick="event.stopPropagation(); openEditSubtaskModal(${index})" title="编辑">✎</button>
                            ` : ''}
                        </div>
                    </div>
                    ${hasDetails ? `
                    <div class="subtask-details">
                        ${subtask.description ? `<div class="subtask-description"><span class="field-label">内容预期:</span> ${escapeHtml(subtask.description)}</div>` : ''}
                        ${subtask.detailedContent ? `<div class="subtask-detailed-content"><span class="field-label">具体内容:</span> ${escapeHtml(subtask.detailedContent)}</div>` : ''}
                        ${subtask.expectedWordCount ? `<div class="subtask-word-count"><span class="field-label">预期字数:</span> ${subtask.expectedWordCount} 字</div>` : ''}
                        ${subtask.outcome ? `<div class="subtask-outcome">✓ ${escapeHtml(subtask.outcome)}</div>` : ''}
                    </div>
                    ` : ''}
                </div>
                <div class="subtask-insert-zone" onclick="openAddSubtaskModalAtIndex(${index + 1})" style="margin: 0.5rem 0;">
                    <div class="subtask-insert-btn" style="padding: 0.5rem; text-align: center; border: 1px dashed #9ca3af; border-radius: 4px; cursor: pointer; color: #6b7280; background: #f9fafb;">
                        + 在此处插入子任务
                    </div>
                </div>
            `;
        });
    } else {
        subtasksHtml = `
            <p style="color:#9ca3af;text-align:center;padding:1rem;">暂无内容规划</p>
            <div class="subtask-insert-zone" onclick="openAddSubtaskModalAtIndex(0)" style="margin-top: 1rem;">
                <div class="subtask-insert-btn" style="padding: 0.5rem; text-align: center; border: 1px dashed #9ca3af; border-radius: 4px; cursor: pointer; color: #6b7280; background: #f9fafb;">
                    + 添加第一个子任务
                </div>
            </div>
        `;
    }
    
    planningContent.innerHTML = `
        <div class="plan-info">
            <div class="plan-info-header">
                <div class="plan-info-content" onclick="openEditPlanModal()" style="cursor: pointer;" title="点击编辑">
                    <div class="plan-name">${escapeHtml(plan.name)}</div>
                    ${plan.description ? `<div class="plan-description">${escapeHtml(plan.description)}</div>` : ''}
                </div>
                <button class="subtask-btn" onclick="openEditPlanModal()" title="编辑规划">✎</button>
            </div>
            <span class="plan-state-badge ${plan.state || 'todo'}">${plan.state || 'todo'}</span>
        </div>
        <div class="subtasks-section">
            <h3>内容规划</h3>
            <div class="subtask-list">
                ${subtasksHtml}
            </div>
        </div>
    `;
    
    // 保存当前规划到全局变量，供编辑使用
    window.currentPlan = plan;
    
    // 自动滚动到底部
    planningContent.scrollTo({
        top: planningContent.scrollHeight,
        behavior: 'smooth'
    });
}

// 获取状态图标
function getStateIcon(state) {
    switch(state) {
        case 'todo': return '○';
        case 'in_progress': return '◐';
        case 'done': return '✓';
        case 'abandoned': return '✗';
        default: return '○';
    }
}

// 转义 HTML
function escapeHtml(text) {
    if (!text) return '';
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

// 连接WebSocket
function connectWebSocket() {
    console.warn('connectWebSocket 已废弃：当前页面已迁移到 SSE + /api/novel/input');
}

// 处理结构化内容
function handleStructuredContent(message) {
    const contentType = message.contentType; // CONTENT 或 SYSTEM
    const structureType = message.structureType; // CHAPTER_TITLE, SCENE, SEQUEL, TEXT
    // 优先使用 novelContent（纯小说内容），如果没有则使用 text
    const novelContent = message.novelContent || message.text || '';
    const metadata = message.metadata || {};
    
    if (contentType === 'SYSTEM') {
        // 系统信息现在通过独立的规划信息流处理，这里不再处理
        // 保留此判断以避免错误，但实际处理已移至 PlanningService
        return;
    }
    
    // 小说内容 - 只显示 novelContent 字段
    if (contentType === 'CONTENT') {
        if (structureType === 'CHAPTER_TITLE') {
            // 章节标题：显示在正文中
            // 使用 novelContent 或 metadata.title
            const title = novelContent || metadata.title || `第${metadata.chapterNumber || currentChapter}章`;
            appendChapterTitle(title);
            // 更新当前章节号
            if (metadata.chapterNumber) {
                currentChapter = metadata.chapterNumber;
            }
        } else if (structureType === 'SCENE') {
            // Scene标记：作为元数据，不显示在正文中，但可以显示图标
            const sceneTitle = metadata.title || `Scene ${metadata.sceneNumber || ''}`;
            appendStructureMetadata('SCENE', sceneTitle, metadata);
        } else if (structureType === 'SEQUEL') {
            // Sequel标记：作为元数据，不显示在正文中，但可以显示图标
            const sequelTitle = metadata.title || `Sequel ${metadata.sequelNumber || ''}`;
            appendStructureMetadata('SEQUEL', sequelTitle, metadata);
        } else if (structureType === 'TEXT' || !structureType) {
            // 普通文本：只显示 novelContent（纯小说内容）
            if (novelContent) {
                accumulatedText += novelContent;
                displayQueue.push(novelContent);
                
                // 如果不在显示中，开始显示
                if (!isDisplaying) {
                    processDisplayQueue();
                }
                
                // 更新字数统计（基于纯小说内容）
                currentWords = countWords(accumulatedText);
                totalWords = (totalWords - countWords(accumulatedText)) + currentWords;
                updateStatistics();
            }
        }
        
        // 更新状态提示
        updateCurrentStep('正在生成第' + currentChapter + '章，已生成 ' + formatNumber(currentWords) + ' 字...');
    }
}

// 追加章节标题
function appendChapterTitle(title) {
    if (isLiveMode) {
        const liveContent = document.getElementById('liveContent');
        const titleDiv = document.createElement('h1');
        titleDiv.className = 'chapter-title';
        titleDiv.textContent = title;
        liveContent.appendChild(titleDiv);
        
        // 自动滚动
        const container = document.querySelector('.live-container');
        container.scrollTo({
            top: container.scrollHeight,
            behavior: 'smooth'
        });
    } else {
        const contentDiv = document.getElementById('generatedContent');
        const contentInner = contentDiv.querySelector('.content-inner');
        
        if (contentInner) {
            if (contentInner.querySelector('.text-center')) {
                contentInner.innerHTML = '';
            }
            
            const titleDiv = document.createElement('h2');
            titleDiv.className = 'chapter-title';
            titleDiv.textContent = title;
            contentInner.appendChild(titleDiv);
            
            // 章节标题时保存内容到历史
            saveContentToHistory();
            
            if (!contentScrollLocked) {
                contentDiv.scrollTo({
                    top: contentDiv.scrollHeight,
                    behavior: 'smooth'
                });
            }
        } else {
            // 兼容旧代码
            if (contentDiv.querySelector('.text-center')) {
                contentDiv.innerHTML = '<div class="content-inner"></div>';
            }
            const inner = contentDiv.querySelector('.content-inner');
            if (inner) {
                const titleDiv = document.createElement('h2');
                titleDiv.className = 'chapter-title';
                titleDiv.textContent = title;
                inner.appendChild(titleDiv);
                
                // 章节标题时保存内容到历史
                saveContentToHistory();
                
                if (!contentScrollLocked) {
                    contentDiv.scrollTo({
                        top: contentDiv.scrollHeight,
                        behavior: 'smooth'
                    });
                }
            }
        }
    }
}

// 追加结构化元数据（Scene/Sequel）
function appendStructureMetadata(type, title, metadata) {
    // 在最后一个段落或文本块后添加元数据图标
    const contentDiv = isLiveMode 
        ? document.getElementById('liveContent')
        : document.getElementById('generatedContent');
    
    if (!contentDiv) return;
    
    // 查找最后一个段落或文本块
    let lastElement = contentDiv.lastElementChild;
    if (!lastElement || lastElement.tagName === 'H1' || lastElement.tagName === 'H2') {
        // 如果没有段落，创建一个
        lastElement = document.createElement('p');
        contentDiv.appendChild(lastElement);
    }
    
    // 添加元数据图标
    const metadataIcon = document.createElement('span');
    metadataIcon.className = 'structure-metadata';
    metadataIcon.title = `${type}: ${title}`;
    metadataIcon.innerHTML = '<i class="bi bi-info-circle"></i>';
    metadataIcon.setAttribute('data-type', type);
    metadataIcon.setAttribute('data-title', title);
    metadataIcon.setAttribute('data-metadata', JSON.stringify(metadata));
    
    // 添加点击事件显示详细信息
    metadataIcon.addEventListener('click', function() {
        showMetadataDetails(type, title, metadata);
    });
    
    // 如果最后一个元素是段落，在段落末尾添加
    if (lastElement.tagName === 'P') {
        lastElement.appendChild(metadataIcon);
    } else {
        // 否则创建新段落
        const p = document.createElement('p');
        p.appendChild(metadataIcon);
        contentDiv.appendChild(p);
    }
}

// 显示元数据详细信息
function showMetadataDetails(type, title, metadata) {
    const details = {
        'SCENE': '场景',
        'SEQUEL': '后续'
    };
    
    const typeName = details[type] || type;
    const message = `${typeName}: ${title}`;
    
    // 可以使用模态框或提示框显示
    alert(message);
    // 或者使用更优雅的提示方式
    // showToast(message);
}

// 处理WebSocket消息
function handleWebSocketMessage(message) {
    switch (message.type) {
        case 'CONNECTED':
            console.log('连接成功');
            break;
            
        case 'SYSTEM_MESSAGE':
            // 系统消息：显示在交互对话中
            if (message.message) {
                addSystemMessage(message.message);
            }
            break;
            
        case 'GENERATION_TEXT':
            // 处理结构化内容
            handleStructuredContent(message);
            break;
            
        case 'AGENT_PAUSED':
            // Agent已暂停
            updatePauseResumeButton(true);
            updateCurrentStep('生成已暂停');
            break;
            
        case 'AGENT_RESUMED':
            // Agent已恢复
            updatePauseResumeButton(false);
            updateCurrentStep('生成已恢复');
            break;
            
        case 'GENERATION_COMPLETE':
            // 章节完成，显示章节完成动效
            showChapterCompleteAnimation(currentChapter);
            
            // 章节完成，更新统计
            totalChapters = Math.max(totalChapters, currentChapter);
            totalWords += currentWords;
            currentWords = 0;
            
            // 保存最终内容到历史
            saveContentToHistory();
            addChatMessage('assistant', `第${currentChapter}章生成完成`);
            currentChapter++;
            updateStatistics();
            
            const indicator = document.getElementById('generationIndicator');
            indicator.classList.remove('generating');
            indicator.classList.add('completed');
            document.getElementById('indicatorIcon').className = 'bi bi-check-circle';
            document.getElementById('indicatorText').textContent = '生成完成';
            updateCurrentStep('第' + (currentChapter - 1) + '章生成完成！');
            // 生成完成时，按钮应该显示为暂停状态（不可用）
            updatePauseResumeButton(false);
            const pauseResumeBtn = document.getElementById('pauseResumeBtn');
            if (pauseResumeBtn) pauseResumeBtn.disabled = true;
            break;
            
        case 'USER_PROGRESS':
            // 用户进度通知
            handleUserProgress(message);
            break;
            
        case 'HITL_CHOICE':
            // HITL选择通知（Agent暂停等待用户选择）
            updatePauseResumeButton(true); // Agent已暂停，等待用户选择
            handleHitlChoice(message);
            break;
            
        case 'ERROR':
            alert('生成错误: ' + message.message);
            break;
    }
}

// 处理显示队列
async function processDisplayQueue() {
    if (isDisplaying || displayQueue.length === 0) return;
    
    isDisplaying = true;
    
    while (displayQueue.length > 0 && !pauseDisplay) {
        const text = displayQueue.shift();
        await appendTextWithSpeed(text);
    }
    
    isDisplaying = false;
}

// 按速度追加文本
async function appendTextWithSpeed(text) {
    if (pauseDisplay) return;
    
    const chars = text.split('');
    for (let i = 0; i < chars.length; i++) {
        if (pauseDisplay) break;
        
        const char = chars[i];
        appendText(char);
        
        // 根据显示速度延迟
        await new Promise(resolve => setTimeout(resolve, displaySpeed));
    }
}

// 直接显示内容（用于恢复场景，不使用动画）；大内容用 rAF 避免阻塞后续 SSE 处理
function displayContentImmediate(text) {
    const doRender = () => {
        if (isLiveMode) {
            const liveContent = document.getElementById('liveContent');
            if (liveContent && liveContent.querySelector('.text-center')) {
                liveContent.innerHTML = '';
            }
            if (liveContent) {
                const paragraphs = text.split(/\n\n+/);
                liveContent.innerHTML = paragraphs.map(p => `<p>${escapeHtml(p)}</p>`).join('');
                const container = document.querySelector('.live-container');
                if (container) container.scrollTop = container.scrollHeight;
            }
        } else {
            const contentDiv = document.getElementById('generatedContent');
            const contentInner = contentDiv && contentDiv.querySelector('.content-inner');
            if (contentInner) {
                if (contentInner.querySelector('.text-center')) {
                    contentInner.innerHTML = '';
                }
                const paragraphs = text.split(/\n\n+/);
                contentInner.innerHTML = paragraphs.map(p => `<p>${escapeHtml(p)}</p>`).join('');
                if (!contentScrollLocked && contentDiv) {
                    contentDiv.scrollTop = contentDiv.scrollHeight;
                }
            }
        }
    };
    if (text.length > 2000) {
        requestAnimationFrame(() => { doRender(); });
    } else {
        doRender();
    }
}

// 追加文本到显示区域
function appendText(text) {
    if (isLiveMode) {
        // 直播模式：追加到直播内容区域
        const liveContent = document.getElementById('liveContent');
        
        // 移除初始提示
        if (liveContent.querySelector('.text-center')) {
            liveContent.innerHTML = '';
        }
        
        // 格式化文本（将段落分隔）
        if (!liveContent.innerHTML) {
            liveContent.innerHTML = '<p>' + escapeHtml(text) + '</p>';
        } else {
            const lastP = liveContent.querySelector('p:last-child');
            if (lastP) {
                lastP.innerHTML += escapeHtml(text);
            } else {
                liveContent.innerHTML += '<p>' + escapeHtml(text) + '</p>';
            }
        }
        
        // 自动滚动到底部（平滑滚动）
        const container = document.querySelector('.live-container');
        container.scrollTo({
            top: container.scrollHeight,
            behavior: 'smooth'
        });
    } else {
        // 标准模式：追加到生成内容区域
        const contentDiv = document.getElementById('generatedContent');
        const contentInner = contentDiv.querySelector('.content-inner');
        
        // 移除初始提示
        if (contentInner && contentInner.querySelector('.text-center')) {
            contentInner.innerHTML = '';
        }
        
        if (contentInner) {
            contentInner.textContent += text;
            
            // 如果未锁定滚动，自动滚动到底部
            if (!contentScrollLocked) {
                contentDiv.scrollTo({
                    top: contentDiv.scrollHeight,
                    behavior: 'smooth'
                });
            }
        } else {
            // 兼容旧代码
            if (contentDiv.querySelector('.text-center')) {
                contentDiv.innerHTML = '<div class="content-inner"></div>';
            }
            const inner = contentDiv.querySelector('.content-inner');
            if (inner) {
                inner.textContent += text;
                if (!contentScrollLocked) {
                    contentDiv.scrollTo({
                        top: contentDiv.scrollHeight,
                        behavior: 'smooth'
                    });
                }
            }
        }
    }
}

// 显示章节完成动效
function showChapterCompleteAnimation(chapterNum) {
    if (isLiveMode) {
        const liveContent = document.getElementById('liveContent');
        const chapterDiv = document.createElement('div');
        chapterDiv.className = 'chapter-complete-animation';
        chapterDiv.innerHTML = `
            <div class="chapter-complete-content">
                <i class="bi bi-check-circle-fill"></i>
                <h2>第${chapterNum}章完成</h2>
                <p>章节已生成完成</p>
            </div>
        `;
        liveContent.appendChild(chapterDiv);
        
        // 3秒后移除动效
        setTimeout(() => {
            chapterDiv.remove();
        }, 3000);
    }
}

// 设置显示速度
function setDisplaySpeed(speed) {
    displaySpeed = speed;
    document.getElementById('displaySpeedValue').textContent = speed + 'ms/字符';
}

// 暂停/继续显示
function toggleDisplayPause() {
    pauseDisplay = !pauseDisplay;
    if (!pauseDisplay && displayQueue.length > 0) {
        processDisplayQueue();
    }
}

// HTML转义
function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

// 处理用户进度
function handleUserProgress(message) {
    const text = message.message;
    const status = message.status;
    const step = message.step;
    
    // 更新状态提示
    updateCurrentStep(text);
    
    // 如果是正在进行中，可以改变指示器颜色或动效
    const indicator = document.getElementById('generationIndicator');
    if (indicator) {
        if (status === 'IN_PROGRESS') {
            indicator.style.background = 'linear-gradient(135deg, #10b981 0%, #3b82f6 100%)';
            document.getElementById('indicatorText').textContent = '生成中...';
            // 禁用继续按钮
            const continueBtn = document.getElementById('continueBtn');
            if (continueBtn) continueBtn.disabled = true;
        } else if (status === 'WAITING_FOR_USER') {
            indicator.style.background = 'linear-gradient(135deg, #f59e0b 0%, #d97706 100%)';
            document.getElementById('indicatorText').textContent = '等待决策...';
            // 启用继续按钮
            const continueBtn = document.getElementById('continueBtn');
            if (continueBtn) continueBtn.disabled = false;
            
            // 自动展开系统信息并聚焦输入框
            const systemInfoContent = document.getElementById('systemInfoContent');
            if (systemInfoContent && systemInfoContent.style.display === 'none') {
                toggleSystemInfo();
            }
            const input = document.getElementById('userMessageInput');
            if (input) input.focus();
        }
    }
}

// 处理HITL选择
function handleHitlChoice(message) {
    const choiceId = message.choiceId;
    const prompt = message.prompt || '请选择下一步情节方向：';
    const options = message.options || [];
    const optionMetadata = message.optionMetadata ? JSON.parse(message.optionMetadata) : null;
    const choiceType = message.choiceType || 'ADVANCE_PLOT';
    
    // 显示选择弹窗
    showHitlChoiceModal(choiceId, prompt, options, optionMetadata, choiceType);
}

// 显示HITL选择弹窗
function showHitlChoiceModal(choiceId, prompt, options, optionMetadata, choiceType) {
    // 移除已有的弹窗
    closeHitlChoiceModal();

    // 创建模态框
    const modal = document.createElement('div');
    modal.className = 'modal fade show';
    modal.style.display = 'block';
    modal.style.backgroundColor = 'rgba(0, 0, 0, 0.7)';
    modal.setAttribute('data-bs-backdrop', 'static');
    modal.setAttribute('data-bs-keyboard', 'false');
    modal.id = 'hitlChoiceModal';
    
    // 如果没有元数据，构建默认元数据
    if (!optionMetadata) {
        optionMetadata = options.map((opt, i) => {
            if (i < 3) return { text: opt, type: 'RECOMMENDATION' };
            if (i === 3) return { text: opt, type: 'RANDOM' };
            return { text: opt, type: 'CUSTOM' };
        });
    }

    // 构建选项HTML
    let recommendationsHtml = '';
    let randomOptionHtml = '';
    let customOptionHtml = '';

    optionMetadata.forEach((opt, index) => {
        if (opt.type === 'RECOMMENDATION') {
            recommendationsHtml += `
                <div class="col-md-4 mb-3">
                    <div class="card h-100 choice-card recommendation-card" onclick="selectOptionItem(${index})">
                        <div class="card-body">
                            <div class="choice-badge mb-2"><span class="badge bg-primary">推荐方向 ${index + 1}</span></div>
                            <p class="card-text">${escapeHtml(opt.text)}</p>
                        </div>
                        <input type="radio" name="plotChoice" id="option${index}" value="${index}" style="display:none">
                    </div>
                </div>
            `;
        } else if (opt.type === 'RANDOM') {
            randomOptionHtml = `
                <div class="col-md-6 mb-3">
                    <div class="card choice-card random-card" onclick="selectOptionItem(${index})">
                        <div class="card-body d-flex align-items-center">
                            <i class="bi bi-dice-5 fs-3 me-3 text-success"></i>
                            <div>
                                <h6 class="mb-0">随机重新生成</h6>
                                <small class="text-muted">不满意？换一批试试</small>
                            </div>
                        </div>
                        <input type="radio" name="plotChoice" id="option${index}" value="${index}" style="display:none">
                    </div>
                </div>
            `;
        } else if (opt.type === 'CUSTOM') {
            customOptionHtml = `
                <div class="col-md-6 mb-3">
                    <div class="card choice-card custom-card" onclick="selectOptionItem(${index})">
                        <div class="card-body d-flex align-items-center">
                            <i class="bi bi-pencil-square fs-3 me-3 text-warning"></i>
                            <div>
                                <h6 class="mb-0">自定义情节</h6>
                                <small class="text-muted">我有更好的主意</small>
                            </div>
                        </div>
                        <input type="radio" name="plotChoice" id="option${index}" value="${index}" style="display:none">
                    </div>
                </div>
            `;
        }
    });
    
    modal.innerHTML = `
        <div class="modal-dialog modal-dialog-centered modal-xl">
            <div class="modal-content border-0 shadow-lg" style="background: #f8f9fa;">
                <div class="modal-header bg-dark text-white border-0 py-3">
                    <h5 class="modal-title d-flex align-items-center">
                        <i class="bi bi-magic me-2"></i>
                        <span>创作者决策点</span>
                    </h5>
                    <div class="ms-auto small opacity-75">
                        <span class="badge bg-secondary">${choiceType}</span>
                    </div>
                </div>
                <div class="modal-body p-4">
                    <div class="prompt-section mb-4 p-3 bg-white rounded shadow-sm border-start border-4 border-primary">
                        <h6 class="text-primary mb-2"><i class="bi bi-chat-dots-fill me-2"></i>剧情引导</h6>
                        <p class="lead mb-0" style="font-size: 1.1rem; line-height: 1.6;">${escapeHtml(prompt)}</p>
                    </div>
                    
                    <h6 class="section-title mb-3 text-muted fw-bold small text-uppercase tracking-wider">
                        推荐的情节发展
                    </h6>
                    <div class="row mb-4">
                        ${recommendationsHtml}
                    </div>

                    <h6 class="section-title mb-3 text-muted fw-bold small text-uppercase tracking-wider">
                        其他选项
                    </h6>
                    <div class="row">
                        ${randomOptionHtml}
                        ${customOptionHtml}
                    </div>

                    <div id="customInputContainer" style="display: none;" class="mt-4 p-3 bg-white rounded shadow-sm border">
                        <label class="form-label fw-bold text-warning"><i class="bi bi-pencil me-2"></i>描述您想要的情节：</label>
                        <textarea class="form-control border-0 bg-light" id="customInput" rows="4" placeholder="例如：李晨在撤离途中发现了一名幸存的小女孩，他陷入了救人与执行命令的抉择中..."></textarea>
                    </div>
                </div>
                <div class="modal-footer border-0 p-4 pt-0">
                    <button type="button" class="btn btn-light btn-lg px-4" onclick="closeHitlChoiceModal()">暂不选择</button>
                    <button type="button" class="btn btn-primary btn-lg px-5 shadow" id="submitChoiceBtn" onclick="submitHitlChoice('${choiceId}')" disabled>
                        确认此方向 <i class="bi bi-arrow-right-short ms-1"></i>
                    </button>
                </div>
            </div>
        </div>
        <style>
            .choice-card {
                cursor: pointer;
                transition: all 0.2s ease;
                border: 2px solid transparent;
            }
            .choice-card:hover {
                transform: translateY(-5px);
                box-shadow: 0 10px 20px rgba(0,0,0,0.1);
                border-color: rgba(102, 126, 234, 0.3);
            }
            .choice-card.selected {
                border-color: #667eea;
                background-color: #f0f4ff;
            }
            .recommendation-card.selected { border-color: #0d6efd; background-color: #e7f1ff; }
            .random-card.selected { border-color: #198754; background-color: #e8f5e9; }
            .custom-card.selected { border-color: #ffc107; background-color: #fff8e1; }
            .choice-badge { font-size: 0.8rem; }
            .section-title { letter-spacing: 1px; }
        </style>
    `;
    
    // 添加到页面
    document.body.appendChild(modal);
    
    // 阻止背景滚动
    document.body.style.overflow = 'hidden';
}

// 选中某个选项
function selectOptionItem(index) {
    const cards = document.querySelectorAll('.choice-card');
    cards.forEach(c => c.classList.remove('selected'));
    
    const selectedCard = cards[index];
    selectedCard.classList.add('selected');
    
    const radio = document.getElementById(`option${index}`);
    radio.checked = true;
    
    // 激活按钮
    document.getElementById('submitChoiceBtn').disabled = false;
    
    // 如果是自定义选项，显示输入框
    const isCustom = selectedCard.classList.contains('custom-card');
    document.getElementById('customInputContainer').style.display = isCustom ? 'block' : 'none';
    if (isCustom) {
        document.getElementById('customInput').focus();
    }
}

// 提交HITL选择
async function submitHitlChoice(choiceId) {
    const form = document.getElementById('hitlChoiceForm');
    const selectedOption = form.querySelector('input[name="plotChoice"]:checked');
    
    if (!selectedOption) {
        alert('请选择一个选项');
        return;
    }
    
    const optionIndex = parseInt(selectedOption.value);
    const customInput = optionIndex === 4 ? document.getElementById('customInput').value : null;
    
    try {
        const response = await fetch(`/api/hitl/choices/${choiceId}/select`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({
                optionIndex: optionIndex,
                customInput: customInput
            })
        });
        
        if (response.ok) {
            const choice = await response.json();
            closeHitlChoiceModal();
            
            // 显示选择结果
            const selectedText = optionIndex === 4 && customInput 
                ? customInput 
                : choice.options[choice.selectedOption];
            updateCurrentStep(`已选择：${selectedText}`);
            
            // 如果选择的是选项4（随机重新生成），重新显示弹窗
            if (optionIndex === 3) {
                setTimeout(() => {
                    showHitlChoiceModal(choiceId, choice.prompt, choice.options, choice.choiceType);
                }, 500);
                return; // 不恢复生成，等待用户重新选择
            }
            
            // 恢复生成
            if (ws && ws.readyState === WebSocket.OPEN) {
                ws.send(JSON.stringify({
                    action: 'RESUME_GENERATION',
                    sessionId: sessionId
                }));
                updateCurrentStep('正在根据您的选择继续生成...');
                // 更新按钮状态为运行状态
                updatePauseResumeButton(false);
            }
        } else {
            alert('提交选择失败');
        }
    } catch (error) {
        console.error('提交选择失败:', error);
        alert('提交选择失败: ' + error.message);
    }
}

// 关闭HITL选择弹窗
function closeHitlChoiceModal() {
    const modal = document.getElementById('hitlChoiceModal');
    if (modal) {
        modal.remove();
    }
    document.body.style.overflow = '';
}

// 追加系统信息到系统信息显示区域
function appendSystemText(text) {
    const systemInfoDiv = document.getElementById('systemInfoText');
    if (!systemInfoDiv) return;
    
    // 移除初始提示
    const initialPrompt = systemInfoDiv.querySelector('.text-center');
    if (initialPrompt) {
        initialPrompt.remove();
    }
    
    // 追加文本（转义HTML）
    const textNode = document.createTextNode(text);
    systemInfoDiv.appendChild(textNode);
    
    // 自动滚动到底部
    systemInfoDiv.scrollTo({
        top: systemInfoDiv.scrollHeight,
        behavior: 'smooth'
    });
}

// 发送用户消息
async function sendUserMessage() {
    const input = document.getElementById('userMessageInput');
    const text = input.value.trim();
    if (!text) return;
    
    // 添加用户消息到聊天区域
    addChatMessage('user', text);
    input.value = '';
    
    try {
        updateCurrentStep('正在提交输入...');
        const inputTypeToUse = lastRequiredInputType || 'FREE_TEXT';
        await submitNovelInput(inputTypeToUse, text);
        updateCurrentStep('输入已提交，等待系统继续...');
    } catch (error) {
        console.error('提交输入失败:', error);
        alert('提交输入失败: ' + (error.message || 'unknown'));
        updateCurrentStep('输入提交失败');
    }
}

// 恢复生成
function resumeGeneration() {
    console.warn('resumeGeneration 已废弃：WebSocket 已下线');
}

// 更新暂停/恢复按钮状态
function updatePauseResumeButton(paused) {
    isAgentPaused = paused;
    const btn = document.getElementById('pauseResumeBtn');
    const icon = document.getElementById('pauseResumeIcon');
    const text = document.getElementById('pauseResumeText');
    
    if (btn && icon && text) {
        if (paused) {
            // 暂停状态：显示恢复按钮
            btn.className = 'btn btn-outline-success';
            icon.className = 'bi bi-play-fill';
            text.textContent = '恢复';
        } else {
            // 运行状态：显示暂停按钮
            btn.className = 'btn btn-outline-warning';
            icon.className = 'bi bi-pause-fill';
            text.textContent = '暂停';
        }
    }
}

// 切换系统信息显示区域的折叠状态
function toggleSystemInfo() {
    const systemInfoCard = document.getElementById('systemInfoCard');
    const systemInfoContent = document.getElementById('systemInfoContent');
    const toggleIcon = document.getElementById('systemInfoToggleIcon');
    
    if (systemInfoCard && systemInfoContent && toggleIcon) {
        const isCollapsed = systemInfoContent.style.display === 'none';
        
        if (isCollapsed) {
            systemInfoContent.style.display = 'block';
            toggleIcon.className = 'bi bi-chevron-up';
            systemInfoCard.classList.remove('collapsed');
        } else {
            systemInfoContent.style.display = 'none';
            toggleIcon.className = 'bi bi-chevron-down';
            systemInfoCard.classList.add('collapsed');
        }
    }
}

// 更新当前步骤提示
function updateCurrentStep(step) {
    const stepElement = document.getElementById('currentStep');
    if (stepElement) {
        stepElement.innerHTML = '<i class="bi bi-info-circle me-2"></i>' + step;
    }
}

// 切换直播模式
function toggleLiveMode() {
    isLiveMode = !isLiveMode;
    
    if (isLiveMode) {
        // 切换到直播模式
        document.getElementById('standardMode').style.display = 'none';
        document.getElementById('liveMode').style.display = 'block';
        document.getElementById('mainBody').classList.add('live-mode');
        
        // 将已有内容复制到直播模式
        const standardContent = document.getElementById('generatedContent').textContent;
        document.getElementById('liveContent').innerHTML = escapeHtml(standardContent);
        
        // 强制竖屏显示
        document.querySelector('.live-container').style.maxWidth = '100vw';
    } else {
        // 切换回标准模式
        document.getElementById('standardMode').style.display = 'block';
        document.getElementById('liveMode').style.display = 'none';
        document.getElementById('mainBody').classList.remove('live-mode');
        
        // 将直播内容复制回标准模式
        const liveContent = document.getElementById('liveContent').innerHTML;
        const contentDiv = document.getElementById('generatedContent');
        let contentInner = contentDiv.querySelector('.content-inner');
        if (!contentInner) {
            contentInner = document.createElement('div');
            contentInner.className = 'content-inner';
            contentDiv.appendChild(contentInner);
        }
        contentInner.textContent = liveContent.replace(/<[^>]*>/g, '');
    }
}

// 切换暂停/恢复状态
function togglePauseResume() {
    console.warn('togglePauseResume 已废弃：WebSocket 已下线');
}

// 暂停生成
function pauseGeneration() {
    console.warn('pauseGeneration 已废弃：WebSocket 已下线');
}

// 取消生成
function cancelGeneration() {
    if (novelEventSource) {
        novelEventSource.close();
        novelEventSource = null;
    }
    
    // 关闭规划信息流
    if (planningEventSource) {
        planningEventSource.close();
        planningEventSource = null;
    }
    
    alert('生成已取消');
}

// 添加聊天消息
function addChatMessage(role, text) {
    const chatMessages = document.getElementById('chatMessages');
    if (!chatMessages) return null;
    
    // 移除初始提示
    const initialPrompt = chatMessages.querySelector('.text-center');
    if (initialPrompt) {
        initialPrompt.remove();
    }
    
    const messageDiv = document.createElement('div');
    messageDiv.className = `chat-message ${role}`;
    
    const timeDiv = document.createElement('div');
    timeDiv.className = 'chat-message-time';
    timeDiv.textContent = new Date().toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' });
    
    const textDiv = document.createElement('div');
    textDiv.className = 'chat-message-text';
    textDiv.textContent = text;
    
    messageDiv.appendChild(timeDiv);
    messageDiv.appendChild(textDiv);
    chatMessages.appendChild(messageDiv);
    
    // 自动滚动到底部
    chatMessages.scrollTo({
        top: chatMessages.scrollHeight,
        behavior: 'smooth'
    });
    
    return messageDiv;
}

// 添加系统消息（居中显示）
function addSystemMessage(text) {
    const chatMessages = document.getElementById('chatMessages');
    if (!chatMessages) return null;
    
    // 移除初始提示
    const initialPrompt = chatMessages.querySelector('.text-center');
    if (initialPrompt) {
        initialPrompt.remove();
    }
    
    const messageDiv = document.createElement('div');
    messageDiv.className = 'chat-message system';
    messageDiv.style.textAlign = 'center';
    messageDiv.style.margin = '0.5rem 0';
    messageDiv.style.opacity = '0.7';
    
    const textDiv = document.createElement('div');
    textDiv.className = 'chat-message-text';
    textDiv.style.display = 'inline-block';
    textDiv.style.padding = '0.5rem 1rem';
    textDiv.style.backgroundColor = '#f0f0f0';
    textDiv.style.borderRadius = '12px';
    textDiv.style.fontSize = '0.875rem';
    textDiv.style.color = '#666';
    textDiv.textContent = text;
    
    messageDiv.appendChild(textDiv);
    chatMessages.appendChild(messageDiv);
    
    // 自动滚动到底部
    chatMessages.scrollTo({
        top: chatMessages.scrollHeight,
        behavior: 'smooth'
    });
    
    return messageDiv;
}

// 执行单个subtask
async function executeSubtask(index) {
    if (!window.currentPlan || !window.currentPlan.subtasks || index >= window.currentPlan.subtasks.length) {
        alert('无效的子任务索引');
        return;
    }
    
    const subtask = window.currentPlan.subtasks[index];
    const state = subtask.state || 'todo';
    
    // 检查是否可以执行（必须是第一个未执行的任务）
    let canExecute = true;
    for (let i = 0; i < index; i++) {
        const prevState = window.currentPlan.subtasks[i].state || 'todo';
        if (prevState !== 'done' && prevState !== 'abandoned') {
            canExecute = false;
            alert(`请先执行第 ${i} 个子任务`);
            return;
        }
    }
    
    if (state === 'done' || state === 'abandoned') {
        alert('此任务已完成或已放弃');
        return;
    }
    
    // 显示系统消息
    addSystemMessage(`正在执行任务 ${index}: ${subtask.name || '未命名任务'}`);
    
    try {
        // 调用后端API执行subtask
        const response = await fetch(`/api/novel/subtasks/${index}/execute?novelId=${encodeURIComponent(novelId)}`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({
                sessionId: sessionId
            })
        });
        
        if (!response.ok) {
            throw new Error(`HTTP error! status: ${response.status}`);
        }
        
        // 使用SSE流接收执行结果
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        
        // 创建助手消息容器
        const assistantMsg = addChatMessage('assistant', '');
        const textDiv = assistantMsg ? assistantMsg.querySelector('.chat-message-text') : null;
        if (!textDiv) {
            throw new Error('无法创建消息容器');
        }
        
        let fullText = '';
        let buffer = '';
        
        while (true) {
            const { done, value } = await reader.read();
            if (done) break;
            
            buffer += decoder.decode(value, { stream: true });
            // 解析 SSE 数据
            const lines = buffer.split('\n');
            buffer = lines.pop() || ''; // 保留最后一个不完整的行
            
            for (const line of lines) {
                if (line.startsWith('data:')) {
                    const data = line.substring(5).trim();
                    if (data) {
                        fullText += data;
                        // 更新显示
                        textDiv.textContent = fullText;
                        // 自动滚动到底部
                        const chatMessages = document.getElementById('chatMessages');
                        if (chatMessages) {
                            chatMessages.scrollTo({
                                top: chatMessages.scrollHeight,
                                behavior: 'smooth'
                            });
                        }
                    }
                }
            }
        }
        
        // 处理剩余的 buffer
        if (buffer.startsWith('data:')) {
            const data = buffer.substring(5).trim();
            if (data) {
                fullText += data;
                textDiv.textContent = fullText;
            }
        }
        
        if (!fullText) {
            textDiv.textContent = '(无响应)';
        }
        
    } catch (error) {
        console.error('执行子任务失败:', error);
        addSystemMessage(`执行失败: ${error.message}`);
        alert('执行子任务失败: ' + error.message);
    }
}

// 执行构思功能已移至交互对话中，通过确认规划来执行
// 用户可以通过交互对话中的 INPUT_REQUIRED 事件（CONFIRM_PLAN）来确认并执行构思

// 锁定内容滚动（鼠标移入时）
function lockContentScroll() {
    const contentDiv = document.getElementById('generatedContent');
    if (!contentDiv) return;
    
    contentScrollLocked = true;
    contentDiv.classList.add('scroll-locked');
    
    // 确保有 content-inner
    let contentInner = contentDiv.querySelector('.content-inner');
    if (!contentInner) {
        contentInner = document.createElement('div');
        contentInner.className = 'content-inner';
        const existingContent = contentDiv.innerHTML;
        contentDiv.innerHTML = '';
        contentInner.innerHTML = existingContent;
        contentDiv.appendChild(contentInner);
    }
}

// 解锁内容滚动（鼠标移出时）
function unlockContentScroll() {
    const contentDiv = document.getElementById('generatedContent');
    if (!contentDiv) return;
    
    contentScrollLocked = false;
    contentDiv.classList.remove('scroll-locked');
    
    // 恢复自动滚动到底部
    setTimeout(() => {
        contentDiv.scrollTo({
            top: contentDiv.scrollHeight,
            behavior: 'smooth'
        });
    }, 100);
}

// 保存内容到历史
function saveContentToHistory() {
    const contentDiv = document.getElementById('generatedContent');
    if (!contentDiv) return;
    
    const contentInner = contentDiv.querySelector('.content-inner');
    const content = contentInner ? contentInner.textContent : contentDiv.textContent;
    
    if (content && content.trim()) {
        // 检查是否与最后一条历史相同（避免重复保存）
        if (contentHistory.length > 0) {
            const lastHistory = contentHistory[contentHistory.length - 1];
            if (lastHistory.content === content && lastHistory.chapter === currentChapter) {
                return; // 内容相同，不重复保存
            }
        }
        
        // 移除当前索引之后的历史（如果用户回退后又生成了新内容）
        if (currentHistoryIndex >= 0 && currentHistoryIndex < contentHistory.length - 1) {
            contentHistory = contentHistory.slice(0, currentHistoryIndex + 1);
        }
        
        contentHistory.push({
            content: content,
            timestamp: new Date().toISOString(),
            chapter: currentChapter,
            status: 'draft'  // 草稿；用户确认后改为 accepted
        });
        
        currentHistoryIndex = contentHistory.length - 1;
    }
}

// 显示内容历史
function showContentHistory() {
    if (contentHistory.length === 0) {
        alert('暂无历史记录');
        return;
    }
    
    // 创建历史查看模态框
    const modal = document.createElement('div');
    modal.className = 'modal fade show';
    modal.style.display = 'block';
    modal.style.backgroundColor = 'rgba(0, 0, 0, 0.7)';
    modal.id = 'contentHistoryModal';
    
    const historyList = contentHistory.map((item, index) => {
        const date = new Date(item.timestamp).toLocaleString('zh-CN');
        const isActive = index === currentHistoryIndex;
        const status = item.status === 'accepted' ? 'accepted' : 'draft';
        const statusLabel = status === 'accepted' ? '已接受' : '草稿';
        const statusBadgeClass = status === 'accepted' ? 'bg-success' : 'bg-secondary';
        return `
            <div class="list-group-item ${isActive ? 'active' : ''}" onclick="loadHistoryContent(${index})" style="cursor: pointer;">
                <div class="d-flex justify-content-between align-items-center">
                    <div>
                        <h6 class="mb-1">第 ${item.chapter} 章</h6>
                        <small class="text-muted">${date}</small>
                    </div>
                    <div class="d-flex align-items-center gap-2">
                        <span class="badge ${statusBadgeClass}">${statusLabel}</span>
                        ${isActive ? '<span class="badge bg-primary">当前</span>' : ''}
                    </div>
                </div>
            </div>
        `;
    }).join('');
    
    modal.innerHTML = `
        <div class="modal-dialog modal-lg">
            <div class="modal-content">
                <div class="modal-header">
                    <h5 class="modal-title">
                        <i class="bi bi-clock-history me-2"></i>内容历史
                    </h5>
                    <button type="button" class="btn-close" onclick="closeContentHistory()"></button>
                </div>
                <div class="modal-body" style="max-height: 70vh; overflow-y: auto;">
                    <div class="list-group">
                        ${historyList}
                    </div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-secondary" onclick="closeContentHistory()">关闭</button>
                    <button type="button" class="btn btn-primary" onclick="loadHistoryContent(${currentHistoryIndex})">恢复当前</button>
                </div>
            </div>
        </div>
    `;
    
    document.body.appendChild(modal);
}

// 加载历史内容
function loadHistoryContent(index) {
    if (index < 0 || index >= contentHistory.length) return;
    
    const historyItem = contentHistory[index];
    const contentDiv = document.getElementById('generatedContent');
    let contentInner = contentDiv.querySelector('.content-inner');
    
    if (!contentInner) {
        contentInner = document.createElement('div');
        contentInner.className = 'content-inner';
        contentDiv.appendChild(contentInner);
    }
    
    // 使用 innerHTML 以保留格式（如果有）
    contentInner.innerHTML = '';
    const lines = historyItem.content.split('\n');
    lines.forEach(line => {
        if (line.trim()) {
            if (line.startsWith('###') || line.startsWith('##')) {
                const h2 = document.createElement('h2');
                h2.className = 'chapter-title';
                h2.textContent = line.replace(/^#+\s*/, '');
                contentInner.appendChild(h2);
            } else {
                const p = document.createElement('p');
                p.textContent = line;
                contentInner.appendChild(p);
            }
        }
    });
    
    currentHistoryIndex = index;
    closeContentHistory();
}

// 关闭内容历史模态框
function closeContentHistory() {
    const modal = document.getElementById('contentHistoryModal');
    if (modal) {
        modal.remove();
    }
}

// 打开编辑规划模态框
function openEditPlanModal() {
    if (!window.currentPlan) {
        alert('当前没有可编辑的规划');
        return;
    }
    
    const plan = window.currentPlan;
    const modal = document.createElement('div');
    modal.className = 'modal fade show';
    modal.style.display = 'block';
    modal.style.backgroundColor = 'rgba(0, 0, 0, 0.7)';
    modal.id = 'editPlanModal';
    
    modal.innerHTML = `
        <div class="modal-dialog">
            <div class="modal-content">
                <div class="modal-header">
                    <h5 class="modal-title">编辑规划</h5>
                    <button type="button" class="btn-close" onclick="closeEditPlanModal()"></button>
                </div>
                <div class="modal-body">
                    <div class="mb-3">
                        <label class="form-label">规划名称</label>
                        <input type="text" class="form-control" id="editPlanName" value="${escapeHtml(plan.name || '')}">
                    </div>
                    <div class="mb-3">
                        <label class="form-label">规划描述</label>
                        <textarea class="form-control" id="editPlanDescription" rows="3">${escapeHtml(plan.description || '')}</textarea>
                    </div>
                    <div class="mb-3">
                        <label class="form-label">预期结果</label>
                        <textarea class="form-control" id="editPlanExpectedOutcome" rows="2">${escapeHtml(plan.expectedOutcome || '')}</textarea>
                    </div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-secondary" onclick="closeEditPlanModal()">取消</button>
                    <button type="button" class="btn btn-primary" onclick="savePlanEdit()">保存</button>
                    <button type="button" class="btn btn-success" onclick="regenerateSubtasks()">重新生成子任务</button>
                </div>
            </div>
        </div>
    `;
    
    document.body.appendChild(modal);
}

// 关闭编辑规划模态框
function closeEditPlanModal() {
    const modal = document.getElementById('editPlanModal');
    if (modal) {
        modal.remove();
    }
}

// 保存规划编辑
async function savePlanEdit() {
    const name = document.getElementById('editPlanName').value.trim();
    const description = document.getElementById('editPlanDescription').value.trim();
    const expectedOutcome = document.getElementById('editPlanExpectedOutcome').value.trim();
    
    if (!name) {
        alert('规划名称不能为空');
        return;
    }
    
    try {
        const response = await fetch(`/api/novels/${novelId}/planning`, {
            method: 'PUT',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({ name, description, expectedOutcome })
        });
        
        if (response.ok) {
            closeEditPlanModal();
            // 规划会自动通过SSE更新
        } else {
            const error = await response.text();
            alert('保存失败: ' + error);
        }
    } catch (error) {
        console.error('保存规划失败:', error);
        alert('保存错误: ' + error.message);
    }
}

// 重新生成子任务
async function regenerateSubtasks() {
    const name = document.getElementById('editPlanName').value.trim();
    const description = document.getElementById('editPlanDescription').value.trim();
    const expectedOutcome = document.getElementById('editPlanExpectedOutcome').value.trim();
    
    if (!name) {
        alert('规划名称不能为空');
        return;
    }
    
    if (!confirm('确定要重新生成子任务吗？这将根据当前修改后的规划内容重新生成所有子任务，现有的子任务将被替换。')) {
        return;
    }
    
    try {
        // 先保存规划信息
        const saveResponse = await fetch(`/api/novels/${novelId}/planning`, {
            method: 'PUT',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({ name, description, expectedOutcome })
        });
        
        if (!saveResponse.ok) {
            const error = await saveResponse.text();
            alert('保存规划失败: ' + error);
            return;
        }
        
        // 然后重新生成子任务
        const regenerateResponse = await fetch(`/api/novel/planning/regenerate-subtasks?novelId=${encodeURIComponent(novelId)}`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'}
        });
        
        if (regenerateResponse.ok) {
            closeEditPlanModal();
            // 规划会自动通过SSE更新
        } else {
            const error = await regenerateResponse.text();
            alert('重新生成子任务失败: ' + error);
        }
    } catch (error) {
        console.error('重新生成子任务失败:', error);
        alert('重新生成错误: ' + error.message);
    }
}

// 打开编辑子任务模态框
function openAddSubtaskModalAtIndex(index) {
    if (!window.currentPlan) {
        alert('请先生成规划');
        return;
    }
    
    // 创建或显示添加subtask模态框
    let modal = document.getElementById('addSubtaskModal');
    if (!modal) {
        // 创建模态框
        modal = document.createElement('div');
        modal.id = 'addSubtaskModal';
        modal.className = 'modal fade';
        modal.setAttribute('tabindex', '-1');
        modal.innerHTML = `
            <div class="modal-dialog">
                <div class="modal-content">
                    <div class="modal-header">
                        <h5 class="modal-title">添加子任务</h5>
                        <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
                    </div>
                    <div class="modal-body">
                        <div class="mb-3">
                            <label class="form-label">插入位置</label>
                            <input type="number" class="form-control" id="addSubtaskIndex" value="${index}" min="0">
                        </div>
                        <div class="mb-3">
                            <label class="form-label">内容概括（任务名称）<span class="text-danger">*</span></label>
                            <input type="text" class="form-control" id="addSubtaskName" placeholder="例如：主角登场与定位">
                        </div>
                        <div class="mb-3">
                            <label class="form-label">内容预期</label>
                            <textarea class="form-control" id="addSubtaskDescription" rows="2" placeholder="读者在这一段之后应获得的关键信息/感受"></textarea>
                        </div>
                        <div class="mb-3">
                            <label class="form-label">具体内容</label>
                            <textarea class="form-control" id="addSubtaskDetailedContent" rows="4" placeholder="具体的执行引导：角色名字、年龄、职业，世界观设定，情节事件等"></textarea>
                        </div>
                        <div class="mb-3">
                            <label class="form-label">预期字数</label>
                            <input type="number" class="form-control" id="addSubtaskWordCount" placeholder="例如：500" min="0">
                        </div>
                    </div>
                    <div class="modal-footer">
                        <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">取消</button>
                        <button type="button" class="btn btn-primary" onclick="addSubtask()">添加</button>
                    </div>
                </div>
            </div>
        `;
        document.body.appendChild(modal);
    }
    
    // 设置索引和清空输入
    document.getElementById('addSubtaskIndex').value = index;
    document.getElementById('addSubtaskName').value = '';
    document.getElementById('addSubtaskDescription').value = '';
    document.getElementById('addSubtaskDetailedContent').value = '';
    document.getElementById('addSubtaskWordCount').value = '';
    
    // 显示模态框
    const bsModal = new bootstrap.Modal(modal);
    bsModal.show();
}

function openEditSubtaskModal(index) {
    if (!window.currentPlan || !window.currentPlan.subtasks || index >= window.currentPlan.subtasks.length) {
        alert('子任务不存在');
        return;
    }
    
    const subtask = window.currentPlan.subtasks[index];
    const modal = document.createElement('div');
    modal.className = 'modal fade show';
    modal.style.display = 'block';
    modal.style.backgroundColor = 'rgba(0, 0, 0, 0.7)';
    modal.id = 'editSubtaskModal';
    
    modal.innerHTML = `
        <div class="modal-dialog">
            <div class="modal-content">
                <div class="modal-header">
                    <h5 class="modal-title">编辑内容规划 #${index}</h5>
                    <button type="button" class="btn-close" onclick="closeEditSubtaskModal()"></button>
                </div>
                <div class="modal-body">
                    <div class="mb-3">
                        <label class="form-label">内容概括（任务名称）</label>
                        <input type="text" class="form-control" id="editSubtaskName" value="${escapeHtml(subtask.name || '')}">
                    </div>
                    <div class="mb-3">
                        <label class="form-label">内容预期</label>
                        <textarea class="form-control" id="editSubtaskDescription" rows="2">${escapeHtml(subtask.description || '')}</textarea>
                    </div>
                    <div class="mb-3">
                        <label class="form-label">具体内容</label>
                        <textarea class="form-control" id="editSubtaskDetailedContent" rows="4">${escapeHtml(subtask.detailedContent || '')}</textarea>
                        <div class="form-text">具体的执行引导：角色名字、年龄、职业，世界观设定，情节事件等。可单独重新生成。</div>
                    </div>
                    <div class="mb-3">
                        <label class="form-label">预期字数</label>
                        <input type="number" class="form-control" id="editSubtaskWordCount" value="${subtask.expectedWordCount || ''}" min="0">
                    </div>
                </div>
                <div class="modal-footer">
                    <button type="button" class="btn btn-outline-primary" onclick="regenerateDetailedContent(${index})" title="重新生成具体内容">🔄 重新生成具体内容</button>
                    <button type="button" class="btn btn-danger" onclick="deleteSubtask(${index})" style="margin-right: auto;">删除</button>
                    <button type="button" class="btn btn-secondary" onclick="closeEditSubtaskModal()">取消</button>
                    <button type="button" class="btn btn-primary" onclick="saveSubtaskEdit(${index})">保存</button>
                </div>
            </div>
        </div>
    `;
    
    document.body.appendChild(modal);
}

// 关闭编辑子任务模态框
function closeEditSubtaskModal() {
    const modal = document.getElementById('editSubtaskModal');
    if (modal) {
        modal.remove();
    }
}

// 添加子任务
async function addSubtask() {
    const index = parseInt(document.getElementById('addSubtaskIndex').value) || 0;
    const name = document.getElementById('addSubtaskName').value.trim();
    const description = document.getElementById('addSubtaskDescription').value.trim();
    const detailedContent = document.getElementById('addSubtaskDetailedContent').value.trim();
    const expectedWordCount = parseInt(document.getElementById('addSubtaskWordCount').value) || null;
    
    if (!name) {
        alert('内容概括不能为空');
        return;
    }
    
    try {
        const response = await fetch(`/api/novel/subtasks?novelId=${encodeURIComponent(novelId)}`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({ index, name, description, detailed_content: detailedContent, expected_word_count: expectedWordCount })
        });
        
        if (response.ok) {
            const result = await response.json();
            if (result.success) {
                // 关闭模态框
                const modal = bootstrap.Modal.getInstance(document.getElementById('addSubtaskModal'));
                if (modal) {
                    modal.hide();
                }
                // 规划会自动通过SSE更新（PLAN_CHANGE事件）
                console.log('子任务已添加');
            } else {
                alert('添加失败: ' + (result.error || '未知错误'));
            }
        } else {
            const error = await response.json().catch(() => ({ error: 'HTTP ' + response.status }));
            alert('添加失败: ' + (error.error || '未知错误'));
        }
    } catch (error) {
        console.error('添加子任务失败:', error);
        alert('添加错误: ' + error.message);
    }
}

// 保存子任务编辑
async function saveSubtaskEdit(index) {
    const name = document.getElementById('editSubtaskName').value.trim();
    const description = document.getElementById('editSubtaskDescription').value.trim();
    const detailedContent = document.getElementById('editSubtaskDetailedContent').value.trim();
    const expectedWordCount = parseInt(document.getElementById('editSubtaskWordCount').value) || null;
    
    if (!name) {
        alert('内容概括不能为空');
        return;
    }
    
    try {
        const response = await fetch(`/api/novels/${novelId}/planning/subtasks/${index}`, {
            method: 'PUT',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({ name, description, detailed_content: detailedContent, expected_word_count: expectedWordCount })
        });
        
        if (response.ok) {
            closeEditSubtaskModal();
            // 规划会自动通过SSE更新
        } else {
            const error = await response.text();
            alert('保存失败: ' + error);
        }
    } catch (error) {
        console.error('保存子任务失败:', error);
        alert('保存错误: ' + error.message);
    }
}

// 重新生成具体内容
async function regenerateDetailedContent(index) {
    if (!confirm('确定要重新生成此子任务的具体内容吗？将根据整体计划上下文重新生成。')) {
        return;
    }
    
    const btn = event.target;
    const originalText = btn.innerHTML;
    btn.innerHTML = '⏳ 生成中...';
    btn.disabled = true;
    
    try {
        const response = await fetch(`/api/novel/subtasks/${index}/regenerate-content?novelId=${encodeURIComponent(novelId)}`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'}
        });
        
        if (response.ok) {
            const result = await response.json();
            if (result.success && result.detailedContent) {
                document.getElementById('editSubtaskDetailedContent').value = result.detailedContent;
                console.log('具体内容已重新生成');
            } else {
                alert('生成失败: ' + (result.error || '未知错误'));
            }
        } else {
            const error = await response.json().catch(() => ({ error: 'HTTP ' + response.status }));
            alert('生成失败: ' + (error.error || '未知错误'));
        }
    } catch (error) {
        console.error('重新生成具体内容失败:', error);
        alert('生成错误: ' + error.message);
    } finally {
        btn.innerHTML = originalText;
        btn.disabled = false;
    }
}

// 删除子任务
async function deleteSubtask(index) {
    if (!confirm('确定要删除这个子任务吗？此操作不可撤销。')) {
        return;
    }
    
    try {
        const response = await fetch(`/api/novel/subtasks/${index}?novelId=${encodeURIComponent(novelId)}`, {
            method: 'DELETE',
            headers: {'Content-Type': 'application/json'}
        });
        
        if (response.ok) {
            const result = await response.json();
            if (result.success) {
                closeEditSubtaskModal();
                // Plan will be updated via SSE events
            } else {
                alert('删除失败: ' + (result.error || '未知错误'));
            }
        } else {
            const error = await response.json().catch(() => ({ error: 'HTTP ' + response.status }));
            alert('删除失败: ' + (error.error || '未知错误'));
        }
    } catch (error) {
        console.error('删除子任务失败:', error);
        alert('删除错误: ' + error.message);
    }
}
