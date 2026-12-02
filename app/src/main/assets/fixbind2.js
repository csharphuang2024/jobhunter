const fs = require("fs");
const p = "app.html";
let h = fs.readFileSync(p, "utf8");
if (!h.includes('$("#citySearch").oninput')) {
  const anchor = "    probeSelf();";
  if (h.indexOf(anchor) < 0) { console.log("anchor missing"); process.exit(1); }
  h = h.replace(anchor,
`    $("#citySearch").oninput = function(){ renderCityGrid(this.value); };
    $("#citySearch").onkeydown = function(e){ if (e.key === "Enter") { var f = document.querySelector("#cityGrid .chip"); if (f) pickCity(f.dataset.c); } };
    $("#cityClose").onclick = function(){ $("#cityModal").style.display = "none"; };
    $("#cityModal").onclick = function(e){ if (e.target === this) this.style.display = "none"; };
    probeSelf();`);
  fs.writeFileSync(p, h);
}
console.log("ok", h.includes('$("#citySearch").oninput'));
