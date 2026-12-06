/*
 * TuneShelf AdBlock
 * Filtrage réseau basé sur les règles de domaines EasyList / EasyPrivacy.
 * Les règles génériques et cosmétiques ABP ne sont volontairement pas interprétées :
 * on préfère un filtrage conservateur qui ne casse pas le lecteur YouTube Music.
 */
"use strict";

const LIST_URLS = [
  "https://easylist.to/easylist/easylist.txt",
  "https://easylist.to/easylist/easyprivacy.txt"
];
const REFRESH_INTERVAL = 24 * 60 * 60 * 1000;
const BLOCKED = new Set();
const ALLOWED = new Set([
  "youtube.com", "googlevideo.com", "ytimg.com", "google.com",
  "gstatic.com", "googleapis.com", "googleusercontent.com"
]);

function normalizeHost(host) {
  return String(host || "").toLowerCase().replace(/^\.+|\.+$/g, "");
}

function isProtectedHost(host) {
  host = normalizeHost(host);
  return [...ALLOWED].some(root => host === root || host.endsWith("." + root));
}

function parseLists(texts) {
  const blocked = new Set();
  const allowed = new Set();

  for (const text of texts) {
    for (const raw of text.split(/\r?\n/)) {
      const line = raw.trim();
      if (!line || line.startsWith("!") || line.startsWith("[") || line.includes("#")) continue;

      // Sous-ensemble sûr des règles ABP : ||nom-de-domaine^ avec options éventuelles.
      // Les règles comportant des contraintes de domaine ou des exceptions complexes
      // sont ignorées plutôt que transformées de façon incorrecte.
      const exception = line.startsWith("@@");
      const candidate = exception ? line.slice(2) : line;
      const match = candidate.match(/^\\|\\|([a-z0-9.-]+)\\^(?:\\$third-party)?$/i);
      if (!match) continue;

      const host = normalizeHost(match[1]);
      if (!host || host.includes("..") || isProtectedHost(host)) continue;
      (exception ? allowed : blocked).add(host);
    }
  }

  for (const host of allowed) blocked.delete(host);
  return { blocked: [...blocked], allowed: [...allowed] };
}

function matchesDomain(host, rules) {
  host = normalizeHost(host);
  for (const rule of rules) {
    if (host === rule || host.endsWith("." + rule)) return true;
  }
  return false;
}

function siteRoot(host) {
  const parts = normalizeHost(host).split(".");
  return parts.length >= 2 ? parts.slice(-2).join(".") : host;
}

function shouldBlock(details) {
  if (!details || details.type === "main_frame") return false;

  let request;
  let source;
  try {
    request = new URL(details.url);
    source = new URL(details.originUrl || details.documentUrl || "");
  } catch (_) {
    return false;
  }

  if (request.protocol !== "https:" && request.protocol !== "http:") return false;
  const host = normalizeHost(request.hostname);
  const sourceHost = normalizeHost(source.hostname);
  if (!host || !sourceHost || isProtectedHost(host)) return false;

  // N'applique les listes qu'aux requêtes tierces.
  if (siteRoot(host) === siteRoot(sourceHost)) return false;
  if (matchesDomain(host, [...allowedDomains])) return false;
  return matchesDomain(host, [...blockedDomains]);
}

let blockedDomains = [];
let allowedDomains = [];

async function loadStoredRules() {
  try {
    const saved = await browser.storage.local.get(["blockedDomains", "allowedDomains"]);
    blockedDomains = Array.isArray(saved.blockedDomains) ? saved.blockedDomains : [];
    allowedDomains = Array.isArray(saved.allowedDomains) ? saved.allowedDomains : [];
  } catch (_) {}
}

async function refreshLists() {
  const last = await browser.storage.local.get("lastRefresh").catch(() => ({}));
  if (Date.now() - (last.lastRefresh || 0) < REFRESH_INTERVAL && blockedDomains.length) return;

  try {
    const responses = await Promise.all(LIST_URLS.map(url =>
      fetch(url, { cache: "no-store" }).then(response => {
        if (!response.ok) throw new Error("HTTP " + response.status);
        return response.text();
      })
    ));
    const parsed = parseLists(responses);
    if (parsed.blocked.length) {
      blockedDomains = parsed.blocked;
      allowedDomains = parsed.allowed;
      await browser.storage.local.set({
        blockedDomains,
        allowedDomains,
        lastRefresh: Date.now()
      });
    }
  } catch (error) {
    console.warn("TuneShelf AdBlock: mise à jour des listes impossible", error);
  }
}

browser.webRequest.onBeforeRequest.addListener(
  details => shouldBlock(details) ? { cancel: true } : {},
  { urls: ["http://*/*", "https://*/*"] },
  ["blocking"]
);

loadStoredRules().then(refreshLists);
browser.runtime.onInstalled.addListener(() => refreshLists());
browser.runtime.onStartup.addListener(() => refreshLists());
