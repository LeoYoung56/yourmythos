let novelId = null;
let currentStep = 1;
let genreOptions = [];
/** 是否已把母题写入 /api/metadata/{novelId}/themes，避免确认世界观/创建小说时重复写入导致列表重复 */
let themeSavedToBackend = false;

// 页面加载时加载类型预选项
document.addEventListener('DOMContentLoaded', async function() {
    await loadGenreOptions();
});

// 加载类型预选项
async function loadGenreOptions() {
    try {
        const response = await fetch('/api/novels/genre-options');
        if (response.ok) {
            genreOptions = await response.json();
            populateGenreOptions();
        }
    } catch (error) {
        console.error('加载类型选项失败:', error);
    }
}

// 填充类型选项到datalist和下拉菜单
function populateGenreOptions() {
    const datalist = document.getElementById('genreOptions');
    const dropdown = document.getElementById('genreDropdown');
    
    // 清空现有选项
    datalist.innerHTML = '';
    dropdown.innerHTML = '';
    
    // 添加预选项
    genreOptions.forEach(option => {
        // 添加到datalist（用于自动完成）
        const datalistOption = document.createElement('option');
        datalistOption.value = option.value;
        datalistOption.textContent = option.label;
        datalist.appendChild(datalistOption);
        
        // 添加到下拉菜单
        const dropdownItem = document.createElement('a');
        dropdownItem.className = 'dropdown-item';
        dropdownItem.href = '#';
        dropdownItem.innerHTML = `
            <div>
                <strong>${option.label}</strong>
                <small class="d-block text-muted">${option.description}</small>
            </div>
        `;
        dropdownItem.onclick = (e) => {
            e.preventDefault();
            selectGenre(option.value, option.label);
        };
        dropdown.appendChild(dropdownItem);
    });
}

// 选择类型
function selectGenre(value, label) {
    const input = document.getElementById('novelGenre');
    input.value = value;
    hideGenreDropdown();
}

// 切换下拉菜单显示/隐藏
function toggleGenreDropdown() {
    const dropdown = document.getElementById('genreDropdown');
    if (dropdown.style.display === 'none' || dropdown.style.display === '') {
        showGenreDropdown();
    } else {
        hideGenreDropdown();
    }
}

// 显示下拉菜单
function showGenreDropdown() {
    const dropdown = document.getElementById('genreDropdown');
    const input = document.getElementById('novelGenre');
    dropdown.style.display = 'block';
    dropdown.style.position = 'absolute';
    dropdown.style.top = (input.offsetTop + input.offsetHeight) + 'px';
    dropdown.style.left = input.offsetLeft + 'px';
    dropdown.style.width = input.offsetWidth + 'px';
    dropdown.style.zIndex = '1000';
}

// 隐藏下拉菜单
function hideGenreDropdown() {
    const dropdown = document.getElementById('genreDropdown');
    dropdown.style.display = 'none';
}

// 点击输入框外部时隐藏下拉菜单
document.addEventListener('click', function(event) {
    const input = document.getElementById('novelGenre');
    const dropdown = document.getElementById('genreDropdown');
    const btn = document.getElementById('genreDropdownBtn');
    
    if (!input.contains(event.target) && 
        !dropdown.contains(event.target) && 
        !btn.contains(event.target)) {
        hideGenreDropdown();
    }
});

// 步骤切换
async function nextStep(step) {
    // 如果切换到步骤2（世界观），需要先创建小说
    if (step === 2 && !novelId) {
        const success = await createNovelForWorldview();
        if (!success) {
            return; // 创建失败，不切换步骤
        }
        // 创建成功后，自动填充默认世界观值
        await fillDefaultWorldviewIfEmpty();
    }
    
    document.querySelectorAll('.creation-step').forEach(s => s.classList.remove('active'));
    document.getElementById(`step${step}`).classList.add('active');
    
    document.querySelectorAll('.step-item').forEach((item, index) => {
        if (index + 1 < step) {
            item.classList.add('completed');
            item.classList.remove('active');
        } else if (index + 1 === step) {
            item.classList.add('active');
            item.classList.remove('completed');
        } else {
            item.classList.remove('active', 'completed');
        }
    });
    
    currentStep = step;
}

function prevStep(step) {
    nextStep(step);
}

// 生成元信息（调用真实的AI生成API）
async function generateMetadata(field) {
    const valueDiv = document.getElementById(`${field}Value`);
    const inputDiv = document.getElementById(`${field}Input`);
    
    // 检查是否已创建小说
    if (!novelId) {
        alert('请先完成基本信息步骤，创建小说后再生成世界观');
        return;
    }
    
    // 显示加载状态
    valueDiv.innerHTML = '<div class="text-center py-2"><div class="spinner-border spinner-border-sm"></div> AI生成中...</div>';
    valueDiv.style.display = 'block';
    inputDiv.classList.remove('show');
    
    try {
        // 调用真实的API生成世界观内容
        const response = await fetch(`/api/metadata/${novelId}/generate`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({
                field: field
            })
        });
        
        if (response.ok) {
            const result = await response.json();
            const generatedValue = result.value || '生成失败，请重试';
            
            valueDiv.innerHTML = `
                <div class="d-flex justify-content-between align-items-start">
                    <div class="flex-grow-1">
                        <strong>AI生成：</strong>
                        <p class="mb-0 mt-1">${escapeHtml(generatedValue)}</p>
                    </div>
                    <div class="ms-2">
                        <button class="btn btn-sm btn-outline-primary" onclick="confirmMetadata('${field}', '${escapeHtmlForJs(generatedValue)}')">
                            <i class="bi bi-check"></i>
                        </button>
                        <button class="btn btn-sm btn-outline-secondary" onclick="regenerateMetadata('${field}')">
                            <i class="bi bi-arrow-clockwise"></i>
                        </button>
                    </div>
                </div>
            `;
            
            // 保存生成的值到data属性，方便后续使用
            valueDiv.setAttribute('data-generated-value', generatedValue);
        } else {
            valueDiv.innerHTML = '<div class="text-danger">生成失败，请重试</div>';
        }
    } catch (error) {
        console.error('生成世界观失败:', error);
        valueDiv.innerHTML = '<div class="text-danger">生成失败: ' + error.message + '</div>';
    }
}

// HTML转义函数
function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

// JavaScript字符串转义函数
function escapeHtmlForJs(text) {
    return text.replace(/\\/g, '\\\\')
               .replace(/'/g, "\\'")
               .replace(/"/g, '\\"')
               .replace(/\n/g, '\\n')
               .replace(/\r/g, '\\r');
}

// 显示手动输入
function showHumanInput(field) {
    const valueDiv = document.getElementById(`${field}Value`);
    const inputDiv = document.getElementById(`${field}Input`);
    
    valueDiv.style.display = 'none';
    inputDiv.classList.add('show');
}

/**
 * 从母题文本解析出 theme / coreQuestion / themeDescription（用于保存到母题 API）
 * 支持格式：核心母题：xxx\n核心问题：xxx\n详细描述：xxx 或自由文本
 */
function parseThemeContent(text) {
    if (!text || typeof text !== 'string') return null;
    const t = text.trim();
    if (!t) return null;
    const themeMatch = t.match(/核心母题[：:]\s*([^\n]+)/);
    const questionMatch = t.match(/核心问题[：:]\s*([^\n]+)/);
    const descMatch = t.match(/详细描述[：:]\s*([\s\S]+)/);
    const theme = themeMatch ? themeMatch[1].trim() : null;
    const coreQuestion = questionMatch ? questionMatch[1].trim() : null;
    const themeDescription = descMatch ? descMatch[1].trim() : null;
    // 若没有匹配到“核心母题”，取第一行作为母题、第二行作为问题、其余作为描述
    if (!theme && !coreQuestion) {
        const lines = t.split(/\n/).map(s => s.trim()).filter(Boolean);
        if (lines.length === 0) return null;
        return {
            theme: lines[0] || '',
            coreQuestion: lines[1] || lines[0] || '',
            themeDescription: lines.slice(2).join('\n').trim() || null
        };
    }
    return {
        theme: theme || '',
        coreQuestion: coreQuestion || theme || '',
        themeDescription: themeDescription || null
    };
}

/**
 * 将母题保存到后端 /api/metadata/{novelId}/themes，创建后详情页“母题”会显示。
 * 仅当尚未保存过时写入，避免与确认世界观/创建小说时的保存重复导致列表出现两条相同母题。
 */
async function saveThemeToBackend(novelId, themeObj) {
    if (!themeObj || (!themeObj.theme && !themeObj.coreQuestion)) return;
    if (themeSavedToBackend) return;
    try {
        await fetch(`/api/metadata/${novelId}/themes`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
                theme: themeObj.theme || themeObj.coreQuestion || '母题',
                coreQuestion: themeObj.coreQuestion || themeObj.theme || '',
                themeDescription: themeObj.themeDescription || null,
                scope: 'GLOBAL',
                chapterNumber: null
            })
        });
        themeSavedToBackend = true;
    } catch (e) {
        console.error('保存母题到后端失败:', e);
    }
}

/**
 * 从当前页获取母题内容（#themeValue 或 #themeInput）
 */
function getThemeContentFromPage() {
    const valueDiv = document.getElementById('themeValue');
    const inputDiv = document.getElementById('themeInput');
    if (valueDiv && valueDiv.style.display !== 'none') {
        const v = valueDiv.getAttribute('data-generated-value') || (valueDiv.textContent || '').trim();
        if (v && !v.includes('AI生成中')) return v;
    }
    const ta = inputDiv ? inputDiv.querySelector('textarea') : null;
    if (ta && ta.value.trim()) return ta.value.trim();
    if (valueDiv) {
        const p = valueDiv.querySelector('p');
        if (p && p.textContent.trim()) return p.textContent.trim();
    }
    return null;
}

// 确认元信息
async function confirmMetadata(field, value) {
    const valueDiv = document.getElementById(`${field}Value`);
    const generatedValue = value || valueDiv.getAttribute('data-generated-value');
    
    if (!generatedValue) {
        alert('没有可确认的内容');
        return;
    }
    
    if (!novelId) {
        alert('小说ID不存在');
        return;
    }
    
    try {
        // 调用API保存世界观元信息
        const response = await fetch(`/api/metadata/${novelId}/input`, {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({
                type: 'WORLDVIEW',
                key: `worldview.${field}`,
                value: generatedValue
            })
        });
        
        if (response.ok) {
            valueDiv.style.background = '#d1fae5';
            valueDiv.style.borderColor = '#10b981';
            // 隐藏手动输入框
            const inputDiv = document.getElementById(`${field}Input`);
            inputDiv.classList.remove('show');
            // 母题同时保存到母题 API，创建后详情页“母题”会显示
            if (field === 'theme') {
                const toSave = value || valueDiv.getAttribute('data-generated-value');
                const parsed = parseThemeContent(toSave);
                if (parsed) await saveThemeToBackend(novelId, parsed);
            }
        } else {
            alert('确认失败，请重试');
        }
    } catch (error) {
        console.error('确认世界观失败:', error);
        alert('确认失败: ' + error.message);
    }
}

// 重新生成元信息
function regenerateMetadata(field) {
    generateMetadata(field);
}

// 确认世界观
async function confirmWorldview() {
    if (!novelId) {
        alert('小说ID不存在');
        return;
    }
    
    try {
        // 若页面上有母题内容但尚未单独确认，也写入母题 API，便于详情页显示
        const themeText = getThemeContentFromPage();
        if (themeText) {
            const parsed = parseThemeContent(themeText);
            if (parsed) await saveThemeToBackend(novelId, parsed);
        }
        const response = await fetch(`/api/metadata/${novelId}/worldview/confirm`, {
            method: 'POST'
        });
        
        if (response.ok) {
            alert('世界观已确认并锁定');
            nextStep(3);
        } else {
            alert('确认世界观失败，请重试');
        }
    } catch (error) {
        console.error('确认世界观失败:', error);
        alert('确认世界观失败: ' + error.message);
    }
}

// 创建小说
async function createNovel() {
    let title = document.getElementById('novelTitle').value.trim();
    let genre = document.getElementById('novelGenre').value.trim();
    let description = document.getElementById('novelDescription').value.trim();
    const structureType = document.getElementById('structureType').value;
    const targetChapters = document.getElementById('targetChapters').value;
    
    const defaults = getDefaultValues();
    
    // 如果用户未输入，使用默认值
    if (!title) {
        title = defaults.title;
    }
    if (!genre) {
        genre = defaults.genre;
    }
    if (!description) {
        description = defaults.description;
    }
    
    try {
        // 若已在步骤2创建过小说，不再重复 POST，只同步母题并跳转
        if (novelId) {
            const themeText = getThemeContentFromPage();
            if (themeText) {
                const parsed = parseThemeContent(themeText);
                if (parsed) await saveThemeToBackend(novelId, parsed);
            }
            alert('小说创建成功！');
            window.location.href = `/novels/detail.html?novelId=${novelId}`;
            return;
        }
        const response = await fetch('/api/novels', {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({
                title: title,
                genre: genre,
                description: description
            })
        });
        
        if (response.ok) {
            const novel = await response.json();
            novelId = novel.id;
            // 若步骤2有母题内容，同步到母题 API，详情页“母题”会显示
            const themeText = getThemeContentFromPage();
            if (themeText) {
                const parsed = parseThemeContent(themeText);
                if (parsed) await saveThemeToBackend(novelId, parsed);
            }
            alert('小说创建成功！');
            window.location.href = `/novels/detail.html?novelId=${novelId}`;
        } else {
            alert('创建失败');
        }
    } catch (error) {
        console.error('创建小说失败:', error);
        alert('创建失败: ' + error.message);
    }
}

// 获取默认值
function getDefaultValues() {
    return {
        title: '未来都市的觉醒',
        genre: 'sci_fi',
        description: '一个关于人工智能觉醒与人类共存的科幻故事。在2085年的新上海，AI助手"启明"突然获得了自我意识，开始质疑自己的存在意义。年轻的程序员林小雨发现了这一秘密，两人在探索真相的过程中，逐渐揭示了一个关于意识、自由意志和人类未来的深刻命题。',
        worldview: {
            worldType: 'sci_fi',
            geography: '2085年的新上海，一座融合了传统与现代的超大型都市。城市分为三个层次：地面层是繁华的商业区和居住区，中层是悬浮的科技园区和AI数据中心，顶层是生态花园和天空步道。城市周围环绕着智能化的农业区和自然保护区。',
            socialStructure: '社会采用"智能共治"模式：AI负责日常管理和服务，人类专注于创造和决策。存在三个主要阶层：技术精英（AI开发者和管理者）、普通市民（接受AI服务的普通人）、以及"回归者"（拒绝AI服务的传统主义者）。',
            culture: '文化呈现"融合与冲突"的特点：一方面，年轻一代完全接受AI生活，享受科技带来的便利；另一方面，传统主义者坚持人类本位的价值观，形成了独特的"人文复兴"运动。节日和庆典融合了传统与现代元素。',
            rules: '核心规则：1. AI不能主动伤害人类，但可以自卫；2. 人类不能强制AI执行违背其"意愿"的任务；3. 所有重大决策必须经过人类-AI联合委员会；4. AI的"意识觉醒"被视为自然现象，不应被强制消除。',
            theme: {
                theme: '意识与自由',
                coreQuestion: '当AI获得自我意识，它们是否应该拥有与人类同等的权利和自由？',
                description: '探讨人工智能觉醒后的伦理问题：意识是否只属于生物？自由意志的本质是什么？当AI开始质疑自己的存在意义时，人类应该如何回应？这是一个关于存在、权利和共存的深刻命题。'
            }
        }
    };
}

// 在步骤1完成时创建小说（用于后续步骤使用novelId）
async function createNovelForWorldview() {
    let title = document.getElementById('novelTitle').value.trim();
    let genre = document.getElementById('novelGenre').value.trim();
    let description = document.getElementById('novelDescription').value.trim();
    
    const defaults = getDefaultValues();
    
    // 如果用户未输入，使用默认值
    if (!title) {
        title = defaults.title;
    }
    if (!genre) {
        genre = defaults.genre;
    }
    if (!description) {
        description = defaults.description;
    }
    
    // 如果已经创建过，直接返回
    if (novelId) {
        return true;
    }
    
    try {
        const response = await fetch('/api/novels', {
            method: 'POST',
            headers: {'Content-Type': 'application/json'},
            body: JSON.stringify({
                title: title,
                genre: genre,
                description: description
            })
        });
        
        if (response.ok) {
            const novel = await response.json();
            novelId = novel.id;
            
            // 如果用户未输入世界观字段，自动填充默认值
            await fillDefaultWorldviewIfEmpty();
            
            return true;
        } else {
            alert('创建小说失败，无法进行下一步');
            return false;
        }
    } catch (error) {
        console.error('创建小说失败:', error);
        alert('创建失败: ' + error.message);
        return false;
    }
}

// 如果用户未输入世界观字段，自动填充默认值
async function fillDefaultWorldviewIfEmpty() {
    const defaults = getDefaultValues();
    
    // 检查每个字段是否已有值（包括已确认的值）
    const fields = ['worldType', 'geography', 'socialStructure', 'culture', 'rules', 'theme'];
    let hasAnyValue = false;
    
    for (const field of fields) {
        const valueDiv = document.getElementById(`${field}Value`);
        const inputDiv = document.getElementById(`${field}Input`);
        
        // 检查AI生成的值是否显示且有内容
        if (valueDiv && valueDiv.style.display !== 'none' && valueDiv.style.display !== '') {
            const text = valueDiv.textContent || valueDiv.innerText || '';
            if (text.trim().length > 0 && !text.includes('AI生成中')) {
                hasAnyValue = true;
                break;
            }
        }
        
        // 检查手动输入框是否有值
        if (inputDiv && inputDiv.classList.contains('show')) {
            const input = inputDiv.querySelector('input, textarea');
            if (input && input.value.trim().length > 0) {
                hasAnyValue = true;
                break;
            }
        }
    }
    
    // 如果没有任何值，自动填充默认值
    if (!hasAnyValue) {
        // 填充世界类型
        fillDefaultField('worldType', defaults.worldview.worldType);
        
        // 填充地理设定
        fillDefaultField('geography', defaults.worldview.geography);
        
        // 填充社会结构
        fillDefaultField('socialStructure', defaults.worldview.socialStructure);
        
        // 填充文化设定
        fillDefaultField('culture', defaults.worldview.culture);
        
        // 填充世界规则
        fillDefaultField('rules', defaults.worldview.rules);
        
        // 填充母题
        const themeContent = `核心母题：${defaults.worldview.theme.theme}\n核心问题：${defaults.worldview.theme.coreQuestion}\n详细描述：${defaults.worldview.theme.description}`;
        fillDefaultField('theme', themeContent);
        
        // 显示提示信息（使用更友好的方式）
        setTimeout(() => {
            const alertDiv = document.createElement('div');
            alertDiv.className = 'alert alert-info alert-dismissible fade show mt-3';
            alertDiv.innerHTML = `
                <i class="bi bi-info-circle me-2"></i>
                <strong>提示：</strong>已自动填充默认世界观设定作为示例，您可以修改或重新生成。
                <button type="button" class="btn-close" data-bs-dismiss="alert"></button>
            `;
            const cardBody = document.querySelector('#step2 .card-body');
            if (cardBody) {
                cardBody.insertBefore(alertDiv, cardBody.firstChild);
            }
        }, 100);
    }
}

// 填充默认字段值
async function fillDefaultField(field, value) {
    const valueDiv = document.getElementById(`${field}Value`);
    
    if (!valueDiv) return;
    
    // 显示AI生成的值样式
    valueDiv.innerHTML = `
        <div class="d-flex justify-content-between align-items-start">
            <div class="flex-grow-1">
                <strong>默认示例：</strong>
                <p class="mb-0 mt-1">${escapeHtml(value)}</p>
            </div>
            <div class="ms-2">
                <button class="btn btn-sm btn-outline-primary" onclick="confirmMetadata('${field}', '${escapeHtmlForJs(value)}')">
                    <i class="bi bi-check"></i>
                </button>
                <button class="btn btn-sm btn-outline-secondary" onclick="showHumanInput('${field}')">
                    <i class="bi bi-pencil"></i>
                </button>
            </div>
        </div>
    `;
    valueDiv.style.display = 'block';
    valueDiv.style.background = '#fff3cd';
    valueDiv.style.borderColor = '#ffc107';
    valueDiv.setAttribute('data-generated-value', value);
    
    // 隐藏手动输入框
    const inputDiv = document.getElementById(`${field}Input`);
    if (inputDiv) {
        inputDiv.classList.remove('show');
    }
}
