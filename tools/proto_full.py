#!/usr/bin/env python3
"""用 Playwright 打开 focus-app.html，对 19 个屏做整页长截图。

- 视口 390×844、deviceScaleFactor 2（与 Paparazzi 780×1688 画布对齐）。
- 滚动容器（.screen / .sheet / .tsheet）按真实 scrollHeight 放开后整页截取，
  不只截首屏；与 Compose captureMode 对齐：隐藏底部导航簇与计时胶囊浮动层。
- 输出 docs/shots/proto/<name>_full.png。

用法：
    python3 tools/proto_full.py [name ...]
"""
import sys
from pathlib import Path

from playwright.sync_api import sync_playwright

ROOT = Path(__file__).resolve().parent.parent
HTML_SRC = ROOT.parent / "focus-app.html"
OUT_DIR = ROOT / "docs" / "shots" / "proto"
OUT_DIR.mkdir(parents=True, exist_ok=True)

# 一条真实任务草稿，供详情 / 弹层类屏使用。
DRAFT = "{id:'t1',title:'读一章书',note:'',due:'2026-12-13',segs:1,min:25}"

# name -> (状态初始化 JS, 整页截取的选择器)
SCREENS = {
    "onboarding0": ("S.route='onboarding'; S.onb=0;", ".onb"),
    "onboarding1": ("S.route='onboarding'; S.onb=1;", ".onb"),
    "onboarding2": ("S.route='onboarding'; S.onb=2;", ".onb"),
    "dashboard": ("S.route='dashboard';", ".screen"),
    "tasks": ("S.route='tasks';", ".screen"),
    "t-all": ("S.route='t-all';", ".screen"),
    "t-today": ("S.route='t-today';", ".screen"),
    "t-due": ("S.route='t-due';", ".screen"),
    "t-done": ("S.route='t-done';", ".screen"),
    "t-del": ("S.route='t-del';", ".screen"),
    "activity": ("S.route='activity';", ".screen"),
    "settings": ("S.route='settings';", ".screen"),
    "search": ("S.route='search';", ".screen"),
    "detail-new": ("S.route='detail'; S.draft={id:'t-new',title:'',note:'',due:null,segs:0,min:25};", ".screen"),
    "detail": (f"S.route='detail'; S.draft={DRAFT};", ".screen"),
    "sheet-due": (f"S.route='detail'; S.draft={DRAFT}; S.sub='due';", ".sheet"),
    "sheet-alloc": (f"S.route='detail'; S.draft={DRAFT}; S.sub='alloc';", ".sheet"),
    "sheet-dur": (f"S.route='detail'; S.draft={DRAFT}; S.sub='dur';", ".sheet"),
    "timer": ("S.timerOpen=true; S.extOpen=false;", ".tsheet"),
}

# captureMode 下隐藏的浮动层：底部导航簇 + 计时胶囊。
HIDE_FLOATERS = """
    const nav = document.getElementById('nav');
    const cap = document.getElementById('capsule');
    if (nav) nav.style.display = 'none';
    if (cap) cap.classList.add('hidden');
"""


def expand_and_capture(page, selector, out: Path):
    """把滚动容器按真实内容高度放开，整页截取（不拉伸、不裁首屏）。

    高度取可见后代的最大底部（而非 scrollHeight，后者会带上清底留白造成多余空段）。
    """
    el = page.locator(selector).first
    el.wait_for(state="visible")
    content_h = page.evaluate(
        """([sel]) => {
            const el = document.querySelector(sel);
            const er = el.getBoundingClientRect();
            let max = 0;
            el.querySelectorAll('*').forEach(e => {
                const r = e.getBoundingClientRect();
                if (r.bottom - er.top > max) max = r.bottom - er.top;
            });
            return Math.ceil(max) + 8;
        }""",
        [selector],
    )
    page.evaluate(
        """([sel, h]) => {
            const el = document.querySelector(sel);
            const phone = document.querySelector('.phone');
            if (phone) { phone.style.height = h + 'px'; phone.style.overflow = 'visible'; }
            el.style.height = h + 'px';
            el.style.overflow = 'visible';
            el.style.position = 'relative';
        }""",
        [selector, content_h],
    )
    page.wait_for_timeout(60)
    el.screenshot(path=str(out))


def main():
    names = sys.argv[1:] or list(SCREENS.keys())
    with sync_playwright() as p:
        browser = p.chromium.launch(executable_path="/usr/local/bin/chromium", headless=True)
        page = browser.new_page(viewport={"width": 390, "height": 844}, device_scale_factor=2)
        # 基准图必须用原型默认主题；历史截图被 localStorage 残留的 theme=5（橙）污染过
        page.add_init_script("try{localStorage.setItem('focus-theme','0')}catch(e){}")
        page.goto(HTML_SRC.as_uri())
        page.evaluate("document.fonts && document.fonts.ready")
        for name in names:
            setup, selector = SCREENS[name]
            page.evaluate(f"(() => {{ {setup} render(); }})()")
            page.evaluate(HIDE_FLOATERS)
            page.wait_for_timeout(80)
            out = OUT_DIR / f"{name}_full.png"
            expand_and_capture(page, selector, out)
            print("OK", out.name)
        browser.close()


if __name__ == "__main__":
    main()
