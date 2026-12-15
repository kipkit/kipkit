// Navigation drawer and client-side search. No dependencies, no network except the local index.
(() => {
  'use strict';
  document.documentElement.classList.add('js');
  document.addEventListener('DOMContentLoaded', () => {
    const root = document.documentElement.dataset.root || './';
    const button = document.querySelector('.menu-btn');
    const sidebar = document.getElementById('sidebar');
    const scrim = document.querySelector('.scrim');

    function setMenu(open) {
      if (!button) return;
      document.body.classList.toggle('nav-open', open);
      button.setAttribute('aria-expanded', String(open));
      button.setAttribute('aria-label', open ? 'Close the menu' : 'Open the menu');
      if (scrim) scrim.hidden = !open;
    }
    if (button && sidebar) {
      button.addEventListener('click', () =>
        setMenu(button.getAttribute('aria-expanded') !== 'true'),
      );
      scrim?.addEventListener('click', () => setMenu(false));
      sidebar.addEventListener('click', (event) => {
        if (event.target instanceof Element && event.target.closest('a')) setMenu(false);
      });
      window
        .matchMedia('(min-width: 61rem)')
        .addEventListener('change', (e) => e.matches && setMenu(false));
    }

    const input = document.getElementById('q');
    const list = document.getElementById('results');
    if (!(input instanceof HTMLInputElement) || !list) return;
    let index = null;
    let loading = null;
    let active = -1;
    let shown = [];

    function load() {
      loading ??= fetch(`${root}assets/search-index.json`)
        .then((response) => response.json())
        .then((data) => (index = data))
        .catch(() => (index = []));
      return loading;
    }

    function close() {
      list.hidden = true;
      input.setAttribute('aria-expanded', 'false');
      input.removeAttribute('aria-activedescendant');
      active = -1;
    }

    function score(entry, terms) {
      const title = entry.t.toLowerCase();
      const heading = entry.h.toLowerCase();
      const text = entry.x.toLowerCase();
      let total = 0;
      for (const term of terms) {
        let hit = 0;
        if (heading.includes(term)) hit = Math.max(hit, heading.startsWith(term) ? 12 : 9);
        if (title.includes(term)) hit = Math.max(hit, 6);
        if (text.includes(term)) hit = Math.max(hit, 3);
        if (hit === 0) return 0;
        total += hit;
      }
      return total;
    }

    function snippet(entry, terms) {
      const lower = entry.x.toLowerCase();
      const at =
        terms
          .map((t) => lower.indexOf(t))
          .filter((i) => i >= 0)
          .sort((a, b) => a - b)[0] ?? 0;
      const start = Math.max(0, at - 30);
      return (
        (start > 0 ? '…' : '') +
        entry.x.slice(start, start + 110) +
        (entry.x.length > start + 110 ? '…' : '')
      );
    }

    function render() {
      const terms = input.value.toLowerCase().split(/\s+/).filter(Boolean);
      list.textContent = '';
      if (terms.length === 0 || !index) return close();
      shown = index
        .map((entry) => ({ entry, s: score(entry, terms) }))
        .filter((hit) => hit.s > 0)
        .sort((a, b) => b.s - a.s)
        .slice(0, 8);
      if (shown.length === 0) {
        const empty = document.createElement('li');
        empty.className = 'empty';
        empty.textContent = 'No results';
        list.append(empty);
      }
      shown.forEach(({ entry }, position) => {
        const item = document.createElement('li');
        item.id = `result-${position}`;
        item.setAttribute('role', 'option');
        const link = document.createElement('a');
        link.href = root + entry.u;
        link.tabIndex = -1;
        const title = document.createElement('strong');
        title.textContent = entry.h === entry.t ? entry.t : `${entry.t} › ${entry.h}`;
        const text = document.createElement('span');
        text.textContent = snippet(entry, terms);
        link.append(title, text);
        item.append(link);
        list.append(item);
      });
      list.hidden = false;
      input.setAttribute('aria-expanded', 'true');
      active = -1;
    }

    function move(delta) {
      if (shown.length === 0) return;
      active = (active + delta + shown.length) % shown.length;
      list.querySelectorAll('[role=option]').forEach((item, i) => {
        item.setAttribute('aria-selected', String(i === active));
        if (i === active) item.scrollIntoView({ block: 'nearest' });
      });
      input.setAttribute('aria-activedescendant', `result-${active}`);
    }

    input.addEventListener('focus', () => void load().then(render));
    input.addEventListener('input', () => void load().then(render));
    input.addEventListener('keydown', (event) => {
      if (event.key === 'ArrowDown') (event.preventDefault(), move(1));
      else if (event.key === 'ArrowUp') (event.preventDefault(), move(-1));
      else if (event.key === 'Escape') (close(), input.blur());
      else if (event.key === 'Enter') {
        const target = list.querySelectorAll('a')[Math.max(active, 0)];
        if (target instanceof HTMLAnchorElement) location.href = target.href;
      }
    });
    document.addEventListener('click', (event) => {
      if (event.target instanceof Node && !event.target.parentElement?.closest('.search')) close();
    });
    document.addEventListener('keydown', (event) => {
      const typing =
        event.target instanceof HTMLElement &&
        /^(INPUT|TEXTAREA|SELECT)$/.test(event.target.tagName);
      if (event.key === '/' && !typing && !event.metaKey && !event.ctrlKey)
        (event.preventDefault(), input.focus());
    });
  });
})();
