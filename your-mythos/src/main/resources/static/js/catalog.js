let novelId = null;           // 来自 URL：有则进入「单本小说目录」；无则进入「小说列表」
let novelTitle = null;       // 单本小说时展示的名称
let currentChapterId = null;
let expandedNovelId = null;   // 小说列表下当前展开的小说 id，至多一个

function getUrlParameter(name) {
    const urlParams = new URLSearchParams(window.location.search);
    return urlParams.get(name);
}

window.onload = function() {
    novelId = getUrlParameter('novelId');
    if (novelId) {
        showCatalogNovelBar(true);
        loadNovelTitleThenChapters();
    } else {
        showCatalogNovelBar(false);
        loadNovelsList();
    }
    document.getElementById('searchInput').addEventListener('input', function(e) {
        filterCatalog(e.target.value);
    });
};

function showCatalogNovelBar(show) {
    const bar = document.getElementById('catalogNovelBar');
    if (bar) bar.style.display = show ? 'block' : 'none';
}

async function loadNovelTitleThenChapters() {
    try {
        const res = await fetch('/api/novels');
        const novels = await res.json();
        const novel = novels.find(n => n.id === novelId);
        if (novel) {
            novelTitle = novel.title || '未命名';
            const titleEl = document.getElementById('catalogNovelTitle');
            if (titleEl) titleEl.textContent = novelTitle;
        }
        await loadCatalog();
    } catch (e) {
        console.error('加载小说信息失败:', e);
        await loadCatalog();
    }
}

async function loadCatalog() {
    if (!novelId) return;
    try {
        const response = await fetch(`/api/novels/${novelId}/chapters`);
        const chapters = await response.json();
        renderChaptersOnly(chapters, novelId);
    } catch (error) {
        console.error('加载目录失败:', error);
    }
}

function renderChaptersOnly(chapters, nid) {
    const treeElement = document.getElementById('catalogTree');
    if (!chapters || chapters.length === 0) {
        treeElement.innerHTML = '<div class="text-center text-muted py-3">暂无章节</div>';
        return;
    }
    chapters.sort((a, b) => (a.chapterNumber || 0) - (b.chapterNumber || 0));
    const id = nid || novelId || '';
    treeElement.innerHTML = chapters.map(chapter => `
        <div class="tree-item" data-chapter-id="${chapter.id}" onclick="loadChapterContent('${chapter.id}', '${id}')">
            <i class="bi bi-file-text tree-item-icon"></i>
            <span>第${chapter.chapterNumber || 0}章: ${escapeHtml(chapter.title || '未命名')}</span>
        </div>
    `).join('');
}

function loadNovelsList() {
    fetch('/api/novels')
        .then(res => res.json())
        .then(novels => {
            novels.sort((a, b) => new Date(b.createdAt || 0) - new Date(a.createdAt || 0));
            renderNovelList(novels);
        })
        .catch(err => {
            console.error('加载小说列表失败:', err);
            document.getElementById('catalogTree').innerHTML = '<div class="text-danger">加载失败</div>';
        });
}

function renderNovelList(novels) {
    const treeElement = document.getElementById('catalogTree');
    if (!novels || novels.length === 0) {
        treeElement.innerHTML = '<div class="text-center text-muted py-3">暂无小说</div>';
        return;
    }
    treeElement.innerHTML = novels.map(novel => `
        <div class="tree-item tree-item-novel" data-novel-id="${novel.id}" id="novel-row-${novel.id}">
            <div class="tree-item-novel-header" onclick="toggleNovelExpand('${novel.id}')">
                <i class="bi bi-chevron-right tree-item-icon"></i>
                <i class="bi bi-chevron-down tree-item-icon"></i>
                <span class="flex-grow-1">${escapeHtml(novel.title || '未命名')}</span>
                <span class="tree-item-close" onclick="event.stopPropagation(); collapseNovel('${novel.id}')" title="收起"><i class="bi bi-chevron-up"></i></span>
            </div>
            <div class="tree-item-children" id="novel-chapters-${novel.id}"></div>
        </div>
    `).join('');
    expandedNovelId = null;
}

function toggleNovelExpand(nid) {
    const row = document.getElementById('novel-row-' + nid);
    if (!row) return;
    const wasExpanded = row.classList.contains('expanded');
    document.querySelectorAll('.tree-item-novel').forEach(r => {
        r.classList.remove('expanded');
    });
    const childrenEl = document.getElementById('novel-chapters-' + nid);
    if (wasExpanded) {
        expandedNovelId = null;
        if (childrenEl) childrenEl.innerHTML = '';
        return;
    }
    expandedNovelId = nid;
    row.classList.add('expanded');
    if (childrenEl && childrenEl.children.length === 0) {
        loadChaptersForNovel(nid, childrenEl);
    }
}

function collapseNovel(nid) {
    const row = document.getElementById('novel-row-' + nid);
    if (!row) return;
    row.classList.remove('expanded');
    expandedNovelId = expandedNovelId === nid ? null : expandedNovelId;
    const childrenEl = document.getElementById('novel-chapters-' + nid);
    if (childrenEl) childrenEl.innerHTML = '';
}

async function loadChaptersForNovel(nid, container) {
    container.innerHTML = '<div class="text-center py-2 text-muted small">加载中...</div>';
    try {
        const res = await fetch(`/api/novels/${nid}/chapters`);
        const chapters = await res.json();
        chapters.sort((a, b) => (a.chapterNumber || 0) - (b.chapterNumber || 0));
        container.innerHTML = chapters.map(chapter => `
            <div class="tree-item" data-chapter-id="${chapter.id}" onclick="loadChapterContent('${chapter.id}', '${nid}')">
                <i class="bi bi-file-text tree-item-icon"></i>
                <span>第${chapter.chapterNumber || 0}章: ${escapeHtml(chapter.title || '未命名')}</span>
            </div>
        `).join('');
    } catch (e) {
        console.error('加载章节失败:', e);
        container.innerHTML = '<div class="text-danger small">加载失败</div>';
    }
}

async function loadChapterContent(chapterId, novelIdParam) {
    currentChapterId = chapterId;
    const nid = novelIdParam || novelId;
    if (!nid) {
        console.error('无法加载章节：缺少小说 ID');
        return;
    }
    document.querySelectorAll('.tree-item[data-chapter-id]').forEach(item => {
        item.classList.toggle('active', item.dataset.chapterId === chapterId);
    });
    try {
        const response = await fetch(`/api/novels/${nid}/chapters/${chapterId}`);
        const chapter = await response.json();
        displayChapterContent(chapter);
    } catch (error) {
        console.error('加载章节内容失败:', error);
    }
}

function displayChapterContent(chapter) {
    const previewElement = document.querySelector('.content-preview');
    if (!previewElement) return;
    previewElement.innerHTML = `
        <h1>第${chapter.chapterNumber || 0}章: ${escapeHtml(chapter.title || '未命名')}</h1>
        <div class="text-muted mb-4">
            <small>
                <i class="bi bi-calendar me-1"></i>${formatDate(chapter.createdAt)}
                <span class="ms-3"><i class="bi bi-file-text me-1"></i>${chapter.wordCount || 0}字</span>
            </small>
        </div>
        <div class="chapter-content">
            ${formatChapterContent(chapter.content || '')}
        </div>
    `;
}

function formatChapterContent(content) {
    if (!content) return '<p class="text-muted">暂无内容</p>';
    const paragraphs = content.split(/\n\n+/);
    return paragraphs.map(p => {
        const trimmed = p.trim();
        if (!trimmed) return '';
        return `<p>${escapeHtml(trimmed)}</p>`;
    }).join('');
}

function filterCatalog(searchTerm) {
    const term = (searchTerm || '').trim().toLowerCase();
    document.querySelectorAll('.tree-item-novel').forEach(item => {
        const header = item.querySelector('.tree-item-novel-header');
        const text = header ? header.textContent : '';
        item.style.display = term === '' || text.toLowerCase().includes(term) ? '' : 'none';
    });
    document.querySelectorAll('.tree-item[data-chapter-id]').forEach(item => {
        const text = item.textContent || '';
        item.style.display = term === '' || text.toLowerCase().includes(term) ? '' : 'none';
    });
}

function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

function formatDate(dateString) {
    if (!dateString) return '';
    return new Date(dateString).toLocaleDateString('zh-CN');
}
