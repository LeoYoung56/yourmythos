// 侧边栏控制
function toggleSidebar() {
    const sidebar = document.getElementById('sidebar');
    const overlay = document.getElementById('sidebarOverlay');
    const isMobile = window.innerWidth <= 768;
    
    if (isMobile) {
        // 移动端：显示/隐藏侧边栏
        sidebar.classList.toggle('show');
        overlay.classList.toggle('show');
    } else {
        // 桌面端：收缩/展开侧边栏
        sidebar.classList.toggle('collapsed');
    }
    
    // 保存状态到localStorage
    localStorage.setItem('sidebarCollapsed', sidebar.classList.contains('collapsed') ? 'true' : 'false');
}

// 页面加载时恢复侧边栏状态
window.addEventListener('DOMContentLoaded', function() {
    const sidebar = document.getElementById('sidebar');
    if (!sidebar) return;
    
    const isMobile = window.innerWidth <= 768;
    
    if (!isMobile) {
        const collapsed = localStorage.getItem('sidebarCollapsed') === 'true';
        if (collapsed) {
            sidebar.classList.add('collapsed');
        }
    }
    
    // 设置当前页面的活动菜单项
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
        else if (href !== '/' && currentPath.startsWith(href)) {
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
    
    // 设置页面标题
    const activeLink = document.querySelector('.menu-link.active');
    if (activeLink) {
        const pageTitle = document.getElementById('pageTitle');
        if (pageTitle) {
            pageTitle.textContent = activeLink.querySelector('.menu-text').textContent;
        }
    }
});

// 窗口大小改变时调整侧边栏
window.addEventListener('resize', function() {
    const sidebar = document.getElementById('sidebar');
    const overlay = document.getElementById('sidebarOverlay');
    const isMobile = window.innerWidth <= 768;
    
    if (isMobile) {
        sidebar.classList.remove('collapsed');
        sidebar.classList.remove('show');
        overlay.classList.remove('show');
    }
});

// 主题切换
function toggleTheme() {
    document.body.classList.toggle('dark-theme');
    const isDark = document.body.classList.contains('dark-theme');
    localStorage.setItem('theme', isDark ? 'dark' : 'light');
}

// 页面加载时恢复主题
window.addEventListener('DOMContentLoaded', function() {
    const theme = localStorage.getItem('theme');
    if (theme === 'dark') {
        document.body.classList.add('dark-theme');
    }
});

// 点击遮罩关闭侧边栏（移动端）
document.addEventListener('click', function(e) {
    const sidebar = document.getElementById('sidebar');
    const overlay = document.getElementById('sidebarOverlay');
    const isMobile = window.innerWidth <= 768;
    
    if (isMobile && sidebar.classList.contains('show')) {
        if (!sidebar.contains(e.target) && !e.target.closest('.topbar-toggle')) {
            sidebar.classList.remove('show');
            overlay.classList.remove('show');
        }
    }
});
