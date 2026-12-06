"use strict";
(async function () {
  try {
    const result = await browser.runtime.sendMessage({type:"get-cosmetics",url:location.href});
    if (!result || !result.selectors) return;
    const style = document.createElement("style");
    style.textContent = result.selectors + " { display:none !important; }";
    (document.documentElement || document).appendChild(style);
  } catch (_) {}
})();
