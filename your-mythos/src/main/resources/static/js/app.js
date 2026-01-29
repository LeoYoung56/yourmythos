// 应用主入口和路由管理
(function() {
    'use strict';
    
    // 路由配置
    const routes = {
        '/': 'index.html',
        '/index.html': 'index.html',
        '/novels.html': 'novels.html',
        '/novels/new.html': 'novels/new-simple.html',
        '/novels/catalog.html': 'novels/catalog.html',
        '/novels/generation.html': 'novels/generation.html'
    };
    
    // 初始化应用
    function initApp() {
        // 加载布局
        loadLayout();
        
        // 设置当前页面活动状态
        setActiveMenuItem();
        
        // 设置页面标题
        setPageTitle();
    }
    
    // 加载布局
    function loadLayout() {
        // 如果页面已经有完整的布局（包括侧边栏和顶部栏），跳过
        if (document.querySelector('.sidebar') && document.querySelector('.topbar')) {
            return;
        }
        
        // 如果已经有侧边栏，只创建缺失的部分
        const hasSidebar = document.querySelector('.sidebar');
        const hasTopbar = document.querySelector('.topbar');
        
        // 创建侧边栏（如果不存在）
        if (!hasSidebar) {
            createSidebar();
        }
        
        // 创建顶部栏（如果不存在）
        if (!hasTopbar) {
            createTopbar();
        }
        
        // 包装现有内容
        wrapContent();
    }
    
    // 创建侧边栏
    function createSidebar() {
        const sidebar = document.createElement('nav');
        sidebar.className = 'sidebar';
        sidebar.id = 'sidebar';
        sidebar.innerHTML = `
            <div class="sidebar-header">
                <h4 class="sidebar-brand">
                    <i class="bi bi-book-half me-2"></i>
                    <span class="sidebar-brand-text">Your Mythos</span>
                </h4>
                <button class="sidebar-toggle" id="sidebarToggle" onclick="toggleSidebar()">
                    <i class="bi bi-chevron-left"></i>
                </button>
            </div>
            
            <ul class="sidebar-menu">
                <li class="menu-item">
                    <a href="/index.html" class="menu-link">
                        <i class="bi bi-house-door"></i>
                        <span class="menu-text">首页</span>
                    </a>
                </li>
                <li class="menu-item">
                    <a href="/novels.html" class="menu-link">
                        <i class="bi bi-journal-text"></i>
                        <span class="menu-text">我的小说</span>
                    </a>
                </li>
                <li class="menu-item">
                    <a href="/novels/catalog.html" class="menu-link">
                        <i class="bi bi-list-ul"></i>
                        <span class="menu-text">目录浏览</span>
                    </a>
                </li>
            </ul>
            
            <div class="sidebar-footer">
                <div class="sidebar-user">
                    <i class="bi bi-person-circle"></i>
                    <span class="menu-text">用户</span>
                </div>
            </div>
        `;
        
        document.body.insertBefore(sidebar, document.body.firstChild);
        
        // 创建遮罩层（如果不存在）
        let overlay = document.getElementById('sidebarOverlay');
        if (!overlay) {
            overlay = document.createElement('div');
            overlay.className = 'sidebar-overlay';
            overlay.id = 'sidebarOverlay';
            overlay.onclick = toggleSidebar;
            document.body.appendChild(overlay);
        }
    }
    
    // 创建顶部栏
    function createTopbar() {
        const topbar = document.createElement('header');
        topbar.className = 'topbar';
        topbar.innerHTML = `
            <button class="topbar-toggle" id="topbarToggle" onclick="toggleSidebar()">
                <i class="bi bi-list"></i>
            </button>
            <div class="topbar-title" id="pageTitle">Your Mythos</div>
            <div class="topbar-actions">
                <button class="btn btn-sm btn-outline-primary" onclick="toggleTheme()">
                    <i class="bi bi-moon-stars"></i>
                </button>
            </div>
        `;
        
        // 找到主内容区域或创建
        let mainContent = document.querySelector('.main-content');
        if (!mainContent) {
            mainContent = document.createElement('div');
            mainContent.className = 'main-content';
            mainContent.id = 'mainContent';
            document.body.appendChild(mainContent);
        }
        
        // 如果顶部栏不存在，才插入
        if (!mainContent.querySelector('.topbar')) {
            mainContent.insertBefore(topbar, mainContent.firstChild);
        }
    }
    
    // 包装现有内容
    function wrapContent() {
        let mainContent = document.querySelector('.main-content');
        if (!mainContent) {
            mainContent = document.createElement('div');
            mainContent.className = 'main-content';
            document.body.appendChild(mainContent);
        }
        
        // 查找内容包装器
        let contentWrapper = mainContent.querySelector('.content-wrapper');
        if (!contentWrapper) {
            // 查找现有的主容器（但不在main-content中的）
            const existingContainers = document.querySelectorAll('.main-container, .container-fluid:not(.main-content .container-fluid), main, .content');
            let existingContainer = null;
            
            // 找到不在main-content中的容器
            for (let container of existingContainers) {
                if (!mainContent.contains(container)) {
                    existingContainer = container;
                    break;
                }
            }
            
            if (existingContainer) {
                contentWrapper = document.createElement('div');
                contentWrapper.className = 'content-wrapper';
                
                // 移动现有内容
                while (existingContainer.firstChild) {
                    contentWrapper.appendChild(existingContainer.firstChild);
                }
                
                // 替换容器
                existingContainer.replaceWith(contentWrapper);
            } else {
                // 检查是否已经有content-wrapper
                contentWrapper = document.querySelector('.content-wrapper');
                if (!contentWrapper) {
                    contentWrapper = document.createElement('div');
                    contentWrapper.className = 'content-wrapper';
                }
            }
            
            // 确保content-wrapper在main-content中
            if (!mainContent.contains(contentWrapper)) {
                mainContent.appendChild(contentWrapper);
            }
        }
    }
    
    // 设置活动菜单项
    function setActiveMenuItem() {
        const currentPath = window.location.pathname;
        const menuLinks = document.querySelectorAll('.menu-link');
        
        menuLinks.forEach(link => {
            const href = link.getAttribute('href');
            let isActive = false;
            
            // 1. 精确匹配
            if (currentPath === href) {
                isActive = true;
            }
            // 2. 特殊处理：novels/detail.html 应该高亮 "我的小说" (/novels.html)
            else if (currentPath === '/novels/detail.html' && href === '/novels.html') {
                isActive = true;
            }
            // 3. 路径前缀匹配（但要排除子路径误匹配）
            // 例如：/novels.html 不应该匹配 /novels/new-simple.html
            else if (href !== '/' && currentPath.startsWith(href)) {
                // 确保不是子路径误匹配
                // 例如：如果 href 是 /novels，currentPath 是 /novels.html，应该匹配
                // 但如果 href 是 /novels/new-simple.html，currentPath 是 /novels.html，不应该匹配
                const nextChar = currentPath.charAt(href.length);
                if (nextChar === '' || nextChar === '/' || nextChar === '?' || nextChar === '#') {
                    isActive = true;
                }
            }
            
            if (isActive) {
                link.classList.add('active');
            } else {
                link.classList.remove('active');
            }
        });
    }
    
    // 设置页面标题
    function setPageTitle() {
        const activeLink = document.querySelector('.menu-link.active');
        const pageTitle = document.getElementById('pageTitle');
        
        if (activeLink && pageTitle) {
            const menuText = activeLink.querySelector('.menu-text');
            if (menuText) {
                pageTitle.textContent = menuText.textContent;
            }
        }
        
        // 也可以从页面标题设置
        const title = document.querySelector('title');
        if (title && pageTitle && !pageTitle.textContent) {
            pageTitle.textContent = title.textContent.replace(' - Your Mythos', '');
        }
    }
    
    // 页面加载时初始化
    if (document.readyState === 'loading') {
        document.addEventListener('DOMContentLoaded', initApp);
    } else {
        initApp();
    }
    
    // 导出全局函数
    window.toggleSidebar = function() {
        const sidebar = document.getElementById('sidebar');
        const overlay = document.getElementById('sidebarOverlay');
        const isMobile = window.innerWidth <= 768;
        
        if (isMobile) {
            sidebar.classList.toggle('show');
            overlay.classList.toggle('show');
        } else {
            sidebar.classList.toggle('collapsed');
        }
        
        // 保存状态
        localStorage.setItem('sidebarCollapsed', sidebar.classList.contains('collapsed') ? 'true' : 'false');
    };
    
    window.toggleTheme = function() {
        document.body.classList.toggle('dark-theme');
        const isDark = document.body.classList.contains('dark-theme');
        localStorage.setItem('theme', isDark ? 'dark' : 'light');
    };
    
})();
