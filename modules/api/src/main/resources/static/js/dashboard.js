const refreshError = document.getElementById('refresh-error');

function showRefreshError() {
    refreshError.textContent = '새로고침하지 못했습니다. 잠시 뒤 다시 시도하세요.';
}

document.body.addEventListener('htmx:beforeRequest', () => { refreshError.textContent = ''; });
document.body.addEventListener('htmx:responseError', showRefreshError);
document.body.addEventListener('htmx:sendError', showRefreshError);
