(function () {
  'use strict';

  function statusUrl() {
    var marker = '/web/';
    var index = window.location.pathname.indexOf(marker);
    if (index < 0) return null;
    var webRoot = window.location.pathname.substring(0, index + marker.length);
    return window.location.origin + webRoot
      + 'wicket/bookmarkable/dev.geoverse.geoserver.gitconfig.GitConfigPage';
  }

  function indicator(url) {
    var existing = document.getElementById('gitconfig-catalog-status');
    if (existing) return existing;
    var link = document.createElement('a');
    link.id = 'gitconfig-catalog-status';
    link.href = url;
    link.setAttribute('aria-label', 'Catalog configuration status');
    link.innerHTML = '<span class="gitconfig-status-light"></span>'
      + '<span class="gitconfig-status-label"></span><code></code>';
    var language = document.querySelector('[aria-label="Language"]');
    var userMenu = document.querySelector('[aria-label="User menu"]');
    if (language && language.parentNode) language.parentNode.insertBefore(link, language.nextSibling);
    else if (userMenu && userMenu.parentNode) userMenu.parentNode.insertBefore(link, userMenu);
    else return null;
    return link;
  }

  function hide(link) {
    if (link) link.classList.remove('visible');
  }

  async function refresh() {
    var url = statusUrl();
    if (!url) return;
    var link = indicator(url);
    if (!link) return;
    try {
      var response = await fetch(url + '?catalogStatus=' + Date.now(), {
        credentials: 'same-origin', cache: 'no-store', headers: { 'X-Requested-With': 'XMLHttpRequest' }
      });
      if (!response.ok) { hide(link); return; }
      var html = await response.text();
      var parsed = new DOMParser().parseFromString(html, 'text/html');
      var source = parsed.getElementById('gitconfig-status-source');
      if (!source || source.dataset.repository !== 'true') { hide(link); return; }
      var clean = source.dataset.clean === 'true';
      var changes = Number(source.dataset.changes || 0);
      var attention = source.dataset.attention === 'true';
      link.className = 'visible ' + (clean && !attention ? 'clean' : 'pending');
      link.querySelector('.gitconfig-status-label').textContent = attention ? 'Catalog attention required' : clean
        ? 'Catalog saved' : changes + ' pending';
      link.querySelector('code').textContent = source.dataset.hash || '';
      link.title = (clean
        ? 'Catalog configuration is fully saved'
        : changes + ' catalog changes are waiting to be saved')
        + '\n' + (source.dataset.backup || '') + '\n' + (source.dataset.activation || '');
    } catch (error) {
      hide(link);
    }
  }

  window.gitConfigRefreshStatus = refresh;

  function start() {
    refresh();
    window.setInterval(refresh, 15000);
    document.addEventListener('visibilitychange', function () {
      if (!document.hidden) refresh();
    });
  }

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', start);
  else start();
}());
