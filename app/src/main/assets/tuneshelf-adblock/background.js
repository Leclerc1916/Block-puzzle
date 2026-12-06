"use strict";
const LISTS = [
 "https://easylist.to/easylist/easylist.txt",
 "https://easylist.to/easylist/easyprivacy.txt",
 "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/filters.txt",
 "https://raw.githubusercontent.com/uBlockOrigin/uAssets/master/filters/quick-fixes.txt"
];
const REFRESH = 12 * 60 * 60 * 1000;
const PROTECTED = ["youtube.com","googlevideo.com","ytimg.com","google.com","gstatic.com","googleapis.com","googleusercontent.com"];
const YT_AD_PATHS = ["/pagead/","/ptracking","/api/stats/ads","/get_midroll_info","/ad_break"];
let rules = [], cosmetics = [], lastRefresh = 0, refreshing = false;

function host(url) { try { return new URL(url).hostname.toLowerCase(); } catch (_) { return ""; } }
function hasDomain(h,d) { return h === d || h.endsWith("." + d); }
function protectedHost(h) { return PROTECTED.some(d => hasDomain(h,d)); }
function thirdParty(a,b) { return !a || !b || a.split(".").slice(-2).join(".") !== b.split(".").slice(-2).join("."); }

function makeRegex(pattern, matchCase) {
 let source = pattern, prefix = "", suffix = "";
 if (source.startsWith("||")) {
   source = source.slice(2);
   const cut = source.search(/[\/^|]/);
   const domain = cut < 0 ? source : source.slice(0,cut);
   const rest = cut < 0 ? "" : source.slice(cut);
   const escaped = domain.replace(/[.+?^{}()|[\]\\]/g,"\\$&");
   const restRegex = rest.replace(/[.+?{}()[\]\\]/g,"\\$&").replace(/\*/g,".*").replace(/\^/g,"(?:[^a-zA-Z0-9_.%-]|$)");
   source = "^[a-z][a-z0-9+.-]*:\\/\\/([^/?#]*\\.)?" + escaped + restRegex;
 } else {
   if (source.startsWith("|")) { source = source.slice(1); prefix = "^"; }
   if (source.endsWith("|")) { source = source.slice(0,-1); suffix = "$"; }
   source = source.replace(/[.+?{}()[\]\\]/g,"\\$&").replace(/\*/g,".*").replace(/\^/g,"(?:[^a-zA-Z0-9_.%-]|$)");
 }
 try { return new RegExp(prefix + source + suffix, matchCase ? "" : "i"); } catch (_) { return null; }
}
function parseOptions(raw) {
 const o = {types:null,notTypes:[],domains:[],notDomains:[],third:null,important:false,matchCase:false};
 if (!raw) return o;
 for (let t of raw.split(",")) {
   t=t.trim().toLowerCase(); if(!t) continue;
   if(t==="third-party" || t==="3p") o.third=true;
   else if(t==="~third-party" || t==="1p") o.third=false;
   else if(t==="important") o.important=true;
   else if(t==="match-case") o.matchCase=true;
   else if(t==="badfilter") return null;
   else if(t.startsWith("domain=")) for(const d0 of t.slice(7).split("|")) { if(d0.startsWith("~")) o.notDomains.push(d0.slice(1)); else o.domains.push(d0); }
   else {
     const neg=t.startsWith("~"), type=neg?t.slice(1):t;
     const aliases={xhr:"xmlhttprequest"};
     const v=aliases[type]||type;
     if(["document","subdocument","script","image","stylesheet","xmlhttprequest","media","font","websocket","other","object","ping","beacon"].includes(v)) {
       if(neg)o.notTypes.push(v); else { if(!o.types)o.types=[]; o.types.push(v); }
     }
   }
 }
 return o;
}
function parseNetwork(line) {
 const exception=line.startsWith("@@"); let body=exception?line.slice(2):line, opts="";
 const dollar=body.lastIndexOf("$"); if(dollar>=0){opts=body.slice(dollar+1);body=body.slice(0,dollar);}
 if(!body || body.startsWith("!") || body.startsWith("[") || body.includes("#"))return null;
 const options=parseOptions(opts); if(!options)return null;
 let regex;
 if(body.startsWith("/") && body.endsWith("/")) { try{regex=new RegExp(body.slice(1,-1),"i");}catch(_){return null;} }
 else regex=makeRegex(body,options.matchCase);
 return regex?{exception,regex,options}:null;
}
function parseCosmetic(line) {
 const exception=line.includes("#@#"), marker=exception?"#@#":"##", i=line.indexOf(marker);
 if(i<0)return null;
 const domains=line.slice(0,i).split(",").map(x=>x.trim().toLowerCase()).filter(Boolean);
 const selector=line.slice(i+marker.length).trim();
 if(!selector || selector.length>800 || selector.includes("{") || selector.includes("}"))return null;
 return {exception,domains,selector};
}
function compile(lines) {
 const net=[], css=[], seen=new Set();
 for(const raw of lines) {
   const line=raw.trim(); if(!line || line.startsWith("!") || line.startsWith("["))continue;
   if(line.includes("##") || line.includes("#@#")){const c=parseCosmetic(line);if(c)css.push(c);continue;}
   if(seen.has(line))continue; seen.add(line);
   const r=parseNetwork(line);if(r){net.push(r);if(net.length>=180000)break;}
 }
 return {net,css};
}
function matchesOptions(r,d,p,h) {
 const o=r.options, type=d.type==="main_frame"?"document":d.type;
 if(o.types && !o.types.includes(type))return false;
 if(o.notTypes.includes(type))return false;
 if(o.third!==null && thirdParty(h,p)!==o.third)return false;
 if(o.domains.length && !o.domains.some(x=>hasDomain(p,x)))return false;
 if(o.notDomains.some(x=>hasDomain(p,x)))return false;
 return true;
}
function blocked(d) {
 if(!d || d.type==="main_frame")return false;
 let u;try{u=new URL(d.url);}catch(_){return false;}
 if(!["http:","https:"].includes(u.protocol))return false;
 const h=u.hostname.toLowerCase(), p=host(d.originUrl||d.documentUrl||d.initiator||"");
 if(h==="youtube.com" || h.endsWith(".youtube.com")) {
   if(YT_AD_PATHS.some(path=>u.pathname.includes(path)))return true;
 }
 // Known external ad delivery hosts; don't block YouTube media/CDN hosts.
 if(protectedHost(h))return false;
 let except=false, important=false, normalBlock=false;
 for(const r of rules) {
   if(!matchesOptions(r,d,p,h) || !r.regex.test(d.url))continue;
   if(r.exception)except=true;
   else if(r.options.important)important=true;
   else normalBlock=true;
 }
 return important || (normalBlock && !except);
}
function cosmeticSelectors(url) {
 const page=host(url), hide=new Set(), allow=new Set();
 for(const r of cosmetics) {
   if(r.domains.length && !r.domains.some(d=>d.startsWith("~")?!hasDomain(page,d.slice(1)):hasDomain(page,d)))continue;
   (r.exception?allow:hide).add(r.selector);
 }
 for(const s of allow)hide.delete(s);
 return [...hide].slice(0,1200).join(", ");
}
async function loadCache() {
 try {
   const s=await browser.storage.local.get(["filterLines","lastRefresh"]);
   const c=compile(s.filterLines||[]);rules=c.net;cosmetics=c.css;lastRefresh=s.lastRefresh||0;
 } catch(e){console.warn("TuneShelf: cache read failed",e);}
}
async function refresh() {
 if(refreshing || (Date.now()-lastRefresh<REFRESH && rules.length))return;
 refreshing=true;
 try {
   const texts=await Promise.all(LISTS.map(async url=>{const r=await fetch(url,{cache:"no-store"});if(!r.ok)throw Error("HTTP "+r.status);return r.text();}));
   const lines=texts.flatMap(t=>t.split(/\r?\n/).map(x=>x.trim()).filter(x=>x&&!x.startsWith("!")&&!x.startsWith("[")));
   const c=compile(lines);
   if(c.net.length){rules=c.net;cosmetics=c.css;lastRefresh=Date.now();await browser.storage.local.set({filterLines:lines,lastRefresh});console.info("TuneShelf AdBlock:",rules.length,"network filters,",cosmetics.length,"cosmetic filters");}
 } catch(e){console.warn("TuneShelf: filter update failed; keeping cached rules",e);}
 finally{refreshing=false;}
}
browser.webRequest.onBeforeRequest.addListener(d=>blocked(d)?{cancel:true}:{},{urls:["http://*/*","https://*/*"]},["blocking"]);
browser.runtime.onMessage.addListener(m=>m&&m.type==="get-cosmetics"?Promise.resolve({selectors:cosmeticSelectors(m.url||"")}):undefined);
loadCache().then(refresh);
browser.runtime.onInstalled.addListener(refresh);
browser.runtime.onStartup.addListener(refresh);
setInterval(refresh,REFRESH);
