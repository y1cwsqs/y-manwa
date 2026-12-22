package com.liar.jmcomicplus.ui.profile

// Only translate recognizable label/button text in same-origin official account forms.
// No credentials, values, form submissions, challenge iframes or cookies are read or changed.
internal const val NHENTAI_CHINESE_FORM_LABELS = """
(() => {
    if (location.origin !== 'https://nhentai.net' || !/^\/(login|register)\/?$/.test(location.pathname)) return;
    const labels = new Map([
        ['username', '用户名'], ['username or email', '用户名或邮箱'], ['email', '邮箱'], ['email address', '邮箱地址'],
        ['password', '密码'], ['confirm password', '确认密码'], ['password confirmation', '确认密码'],
        ['remember me', '记住登录'], ['login', '登录'], ['log in', '登录'], ['sign in', '登录'],
        ['register', '注册'], ['sign up', '注册'], ['create account', '创建账号'],
    ]);
    for (const form of document.querySelectorAll('form')) {
        if (!form.querySelector('input[type="password"]') || new URL(form.action, location.href).origin !== location.origin) continue;
        for (const control of form.querySelectorAll('label, button')) {
            if (control.children.length !== 0) continue;
            const phrase = control.textContent.trim();
            const translation = labels.get(phrase.replace(/:$/, '').toLowerCase());
            if (translation) control.textContent = translation + (phrase.endsWith(':') ? '：' : '');
        }
    }
})();
"""
