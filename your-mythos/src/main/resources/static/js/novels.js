// 加载小说列表
async function loadNovels() {
    try {
        const status = document.getElementById('statusFilter').value;
        const genre = document.getElementById('genreFilter').value;
        
        let url = '/api/novels?';
        if (status) url += `status=${status}&`;
        if (genre) url += `genre=${genre}`;
        
        const response = await fetch(url);
        const novels = await response.json();
        
        displayNovels(novels);
    } catch (error) {
        console.error('加载小说列表失败:', error);
    }
}

// 显示小说列表
function displayNovels(novels) {
    const listElement = document.getElementById('novelList');
    
    if (novels.length === 0) {
        listElement.innerHTML = `
            <div class="col-12">
                <div class="empty-state">
                    <div class="empty-state-icon">
                        <i class="bi bi-journal-x"></i>
                    </div>
                    <h5>暂无小说</h5>
                    <p class="text-muted">创建你的第一部小说开始创作之旅</p>
                    <a href="/novels/new-simple.html" class="btn btn-primary mt-3">
                        <i class="bi bi-plus-lg me-2"></i>新建小说
                    </a>
                </div>
            </div>
        `;
        return;
    }
    
    listElement.innerHTML = novels.map((novel, index) => `
        <div class="col-md-4 slide-in" style="animation-delay: ${index * 0.1}s;">
            <div class="card novel-card h-100">
                <div class="card-body d-flex flex-column">
                    <div class="d-flex justify-content-between align-items-start mb-3">
                        <div class="flex-grow-1">
                            <h5 class="card-title fw-bold mb-2">${escapeHtml(novel.title || '未命名')}</h5>
                            <p class="card-text text-muted small mb-0" style="display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;">
                                ${escapeHtml(novel.description || '暂无描述')}
                            </p>
                        </div>
                        <div class="ms-2">
                            <i class="bi bi-book" style="font-size: 2rem; color: #667eea; opacity: 0.3;"></i>
                        </div>
                    </div>
                    
                    <div class="mb-3">
                        <span class="badge bg-${getStatusColor(novel.status)} me-2">
                            <i class="bi bi-${getStatusIcon(novel.status)} me-1"></i>${getStatusText(novel.status)}
                        </span>
                        ${novel.genre ? `<span class="badge bg-secondary">${novel.genre}</span>` : ''}
                    </div>
                    
                    <div class="mb-3">
                        <div class="d-flex justify-content-between align-items-center mb-1">
                            <small class="text-muted">完成度</small>
                            <small class="text-muted fw-bold">${Math.round(novel.completionRate || 0)}%</small>
                        </div>
                        <div class="progress" style="height: 8px;">
                            <div class="progress-bar" style="width: ${novel.completionRate || 0}%">
                            </div>
                        </div>
                    </div>
                    
                    <div class="mt-auto">
                        <div class="d-flex gap-2">
                            <a href="/novels/detail.html?novelId=${novel.id}" class="btn btn-sm btn-primary flex-fill">
                                <i class="bi bi-eye me-1"></i>查看
                            </a>
                            <a href="/novels/catalog.html?novelId=${novel.id}" class="btn btn-sm btn-info flex-fill">
                                <i class="bi bi-list-ul me-1"></i>目录
                            </a>
                            <a href="/novels/generation.html?novelId=${novel.id}" class="btn btn-sm btn-success flex-fill">
                                <i class="bi bi-play-circle me-1"></i>生成
                            </a>
                            <button class="btn btn-sm btn-danger" onclick="deleteNovel('${novel.id}')" title="删除">
                                <i class="bi bi-trash"></i>
                            </button>
                        </div>
                    </div>
                </div>
            </div>
        </div>
    `).join('');
}

function getStatusIcon(status) {
    switch (status) {
        case 'DRAFT': return 'file-earmark';
        case 'GENERATING': return 'arrow-repeat';
        case 'COMPLETED': return 'check-circle';
        default: return 'circle';
    }
}

function getStatusColor(status) {
    switch (status) {
        case 'DRAFT': return 'secondary';
        case 'GENERATING': return 'warning';
        case 'COMPLETED': return 'success';
        default: return 'secondary';
    }
}

function getStatusText(status) {
    switch (status) {
        case 'DRAFT': return '草稿';
        case 'GENERATING': return '生成中';
        case 'COMPLETED': return '已完成';
        default: return status;
    }
}

function escapeHtml(text) {
    const div = document.createElement('div');
    div.textContent = text;
    return div.innerHTML;
}

// 删除小说
async function deleteNovel(id) {
    if (!confirm('确定要删除这部小说吗？')) {
        return;
    }
    
    try {
        const response = await fetch(`/api/novels/${id}`, {
            method: 'DELETE'
        });
        
        if (response.ok) {
            loadNovels();
        } else {
            alert('删除失败');
        }
    } catch (error) {
        console.error('删除小说失败:', error);
        alert('删除失败: ' + error.message);
    }
}

// 页面加载时加载小说列表
window.onload = function() {
    loadNovels();
    
    // 搜索框实时搜索
    document.getElementById('searchInput').addEventListener('input', function(e) {
        const searchTerm = e.target.value.toLowerCase();
        const cards = document.querySelectorAll('#novelList .card');
        cards.forEach(card => {
            const title = card.querySelector('.card-title').textContent.toLowerCase();
            const description = card.querySelector('.card-text').textContent.toLowerCase();
            if (title.includes(searchTerm) || description.includes(searchTerm)) {
                card.closest('.col-md-4').style.display = '';
            } else {
                card.closest('.col-md-4').style.display = 'none';
            }
        });
    });
};
