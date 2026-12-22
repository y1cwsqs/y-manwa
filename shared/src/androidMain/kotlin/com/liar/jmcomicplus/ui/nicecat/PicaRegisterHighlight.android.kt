package com.liar.jmcomicplus.ui.nicecat

internal fun picaRegisterHighlight(site: OfficialWebSite): String? = when (site) {
    OfficialWebSite.PicaWeb, OfficialWebSite.PicaLinked -> REGISTER_HIGHLIGHT.replace("__PICA_HOST__", site.host)
    else -> null
}

// Only highlights existing controls. Never reads field values, clicks a control or submits a form.
private const val REGISTER_HIGHLIGHT = """
(() => {
    'use strict';
    if (window !== window.top || location.origin !== 'https://__PICA_HOST__') return;
    const STYLE = 'ycomic-pica-register-style';
    const ENTRY = 'data-ycomic-pica-register';
    const QUICK = 'data-ycomic-pica-quick-register';
    if (document.getElementById(STYLE) || !document.head) return;
    const style = document.createElement('style');
    style.id = STYLE;
    style.textContent = `
        button[data-ycomic-pica-register], button[data-ycomic-pica-quick-register] {
            box-sizing: border-box !important;
            inline-size: 100% !important;
            min-block-size: 44px !important;
            border: 1px solid #b73565 !important;
            border-radius: 10px !important;
            padding: 8px 12px !important;
            color: #fff !important;
            background: #94234d !important;
            white-space: normal !important;
            text-align: center !important;
            box-shadow: 0 2px 8px #77214340;
        }
        button[data-ycomic-pica-register] {
            display: flex !important;
            flex-direction: column !important;
            justify-content: center !important;
            align-items: center !important;
            gap: 2px !important;
            font-size: 12px !important;
        }
        button[data-ycomic-pica-register]::before {
            content: '一键注册';
            font-size: 16px;
            font-weight: 800;
            line-height: 1.25;
        }
        button[data-ycomic-pica-quick-register] { font-weight: 800 !important; }
        button[data-ycomic-pica-register]:focus-visible, button[data-ycomic-pica-quick-register]:focus-visible {
            outline: 2px solid #f087b5 !important;
            outline-offset: 2px;
        }
    `;
    document.head.append(style);

    const enterLabels = new Set(['注册新账号', '註冊新帳號', '註冊新帳戶']);
    const quickLabels = new Set(['一键注册', '一鍵註冊']);
    const registerHeadings = new Set(['基本信息', '基本資料', '基本資訊']);
    const label = node => node.textContent.trim().replace(/\s+/g, ' ');
    const visible = node => node.getClientRects().length > 0 &&
        !node.closest('[hidden],[aria-hidden="true"],[inert]') && getComputedStyle(node).visibility === 'visible';
    const findButton = (parent, labels) => [...parent.querySelectorAll('button')].find(
        b => labels.has(label(b)) && !b.matches(':disabled,[aria-disabled="true"]') && visible(b),
    );
    let entry, quick, originalLabel;
    function findQuickButton() {
        for (const heading of document.querySelectorAll('h1,h2,h3,h4')) {
            if (!registerHeadings.has(label(heading)) || !visible(heading)) continue;
            // The heading and button may be in adjacent sections of the site's registration dialog.
            let node = heading.parentElement;
            for (let i = 0; i < 7 && node && !node.matches('html,body,main,#root'); i++, node = node.parentElement) {
                const button = findButton(node, quickLabels);
                if (button) return button;
            }
        }
    }
    function findLoginEntry() {
        for (const password of document.querySelectorAll('input[type="password"][autocomplete="current-password"]')) {
            if (!password.form || !visible(password)) continue;
            const button = findButton(password.form, enterLabels);
            if (button?.type === 'button') return button;
        }
    }
    function update() {
        const nextQuick = findQuickButton();
        const nextEntry = nextQuick ? undefined : findLoginEntry();
        if (quick !== nextQuick) {
            quick?.removeAttribute(QUICK);
            quick = nextQuick;
            quick?.setAttribute(QUICK, '');
        }
        if (entry !== nextEntry) {
            if (entry) {
                entry.removeAttribute(ENTRY);
                if (originalLabel === null) entry.removeAttribute('aria-label');
                else entry.setAttribute('aria-label', originalLabel);
            }
            entry = nextEntry;
            if (entry) {
                originalLabel = entry.getAttribute('aria-label');
                entry.setAttribute(ENTRY, '');
                entry.setAttribute('aria-label', '一键注册，打开注册选项');
            }
        }
    }
    let queued = false;
    const observer = new MutationObserver(() => {
        if (queued) return;
        queued = true;
        requestAnimationFrame(() => { queued = false; update(); });
    });
    observer.observe(document.body || document.documentElement, {
        subtree: true,
        childList: true,
        characterData: true,
        attributes: true,
        attributeFilter: ['class','style','hidden','aria-hidden','inert','disabled','aria-disabled'],
    });
    update();
})()
"""
