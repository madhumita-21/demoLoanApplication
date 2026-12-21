import os
from playwright.sync_api import sync_playwright
H = os.path.dirname(os.path.abspath(__file__))
with sync_playwright() as p:
    b = p.chromium.launch(channel="chrome", headless=True)
    for name in ("architecture", "flow"):
        pg = b.new_page(viewport={"width": 1100, "height": 600}, device_scale_factor=2)
        pg.goto("file://" + os.path.join(H, "diagrams", name + ".html"))
        pg.locator(".wrap").screenshot(path=os.path.join(H, "diagrams", name + ".png"))
    b.close()
