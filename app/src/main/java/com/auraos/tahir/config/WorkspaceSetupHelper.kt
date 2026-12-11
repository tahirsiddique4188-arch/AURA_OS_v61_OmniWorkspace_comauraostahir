package com.auraos.tahir.config

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import java.util.UUID

/**
 * Phone-friendly "No-PC" setup helper for Google Workspace & YouTube Apps Script Bridge.
 * Generates a unique secret token automatically, injects it into the ready-to-paste script,
 * copies it in 1 tap, and auto-detects the deployed Web App URL from the phone clipboard.
 */
object WorkspaceSetupHelper {

    const val APPS_SCRIPT_CREATE_URL = "https://script.google.com/home/projects/create"

    fun ensureToken(existing: String): String {
        val clean = existing.trim()
        if (clean.isNotEmpty()) return clean
        return "aura_" + UUID.randomUUID().toString().replace("-", "").take(12)
    }

    fun buildReadyScript(token: String): String {
        val safeToken = ensureToken(token)
        return """
const SECRET_TOKEN = "$safeToken";

function doPost(e) {
  try {
    const req = JSON.parse((e && e.postData && e.postData.contents) ? e.postData.contents : "{}");
    const token = String(req.token || "").trim();
    if (token !== SECRET_TOKEN) {
      return jsonOut({ ok: false, error: "Unauthorized token." });
    }
    const service = String(req.service || "").toLowerCase();
    const action = String(req.action || "").toLowerCase();
    const payload = req.payload || {};

    if (service === "system" && action === "ping") {
      return jsonOut({ ok: true, message: "AURA OS Workspace & YouTube Bridge Online!" });
    }
    if (service === "gmail") return handleGmail(action, payload);
    if (service === "sheets") return handleSheets(action, payload);
    if (service === "docs") return handleDocs(action, payload);
    if (service === "drive") return handleDrive(action, payload);
    if (service === "calendar") return handleCalendar(action, payload);
    if (service === "youtube") return handleYouTube(action, payload);

    return jsonOut({ ok: false, error: "Unsupported service: " + service });
  } catch (err) {
    return jsonOut({ ok: false, error: "Bridge error: " + err.message });
  }
}

function handleGmail(action, p) {
  if (action === "read_inbox" || action === "search_emails") {
    const query = p.query ? String(p.query) : "in:inbox";
    const limit = Math.min(Number(p.limit || 5), 10);
    const threads = GmailApp.search(query, 0, limit);
    const items = threads.map(function (t) {
      const m = t.getMessages()[t.getMessageCount() - 1];
      return {
        from: m.getFrom(),
        subject: m.getSubject(),
        date: String(m.getDate()),
        snippet: m.getPlainBody().slice(0, 180).replace(/\s+/g, " ")
      };
    });
    return jsonOut({ ok: true, count: items.length, emails: items, summary: "Found " + items.length + " email(s)." });
  }
  if (action === "send_email") {
    const to = String(p.to || "").trim();
    const subject = String(p.subject || "Message from AURA OS").trim();
    const body = String(p.body || "").trim();
    if (!to || !body) return jsonOut({ ok: false, error: "Missing to or body." });
    GmailApp.sendEmail(to, subject, body);
    return jsonOut({ ok: true, summary: "Email sent to " + to + "." });
  }
  if (action === "create_draft") {
    GmailApp.createDraft(String(p.to || ""), String(p.subject || "Draft"), String(p.body || ""));
    return jsonOut({ ok: true, summary: "Gmail draft saved." });
  }
  return jsonOut({ ok: false, error: "Unknown Gmail action: " + action });
}

function handleSheets(action, p) {
  const sheetName = String(p.sheet_name || "AURA_OS_Tracker").trim();
  const ss = findOrCreateSpreadsheet(sheetName);
  const sheet = ss.getActiveSheet();
  if (action === "append_row") {
    const values = Array.isArray(p.values) ? p.values : [new Date().toISOString(), String(p.text || "")];
    sheet.appendRow(values);
    return jsonOut({ ok: true, url: ss.getUrl(), summary: "Saved row to Sheet '" + sheetName + "'." });
  }
  if (action === "read_sheet") {
    const lastRow = Math.min(sheet.getLastRow(), 15);
    const lastCol = Math.min(sheet.getLastColumn(), 8);
    const data = (lastRow > 0 && lastCol > 0) ? sheet.getRange(1, 1, lastRow, lastCol).getValues() : [];
    return jsonOut({ ok: true, url: ss.getUrl(), rows: data, summary: "Read " + data.length + " rows." });
  }
  return jsonOut({ ok: false, error: "Unknown Sheets action: " + action });
}

function handleDocs(action, p) {
  if (action === "create_doc") {
    const title = String(p.title || ("AURA Note " + new Date().toLocaleDateString())).trim();
    const doc = DocumentApp.create(title);
    doc.getBody().setText(String(p.content || "").trim());
    doc.saveAndClose();
    return jsonOut({ ok: true, url: doc.getUrl(), summary: "Created Google Doc '" + title + "'." });
  }
  return jsonOut({ ok: false, error: "Unknown Docs action: " + action });
}

function handleDrive(action, p) {
  if (action === "search_drive") {
    const q = String(p.query || "").trim().split("'").join("");
    const files = q ? DriveApp.searchFiles("title contains '" + q + "' and trashed = false") : DriveApp.getFiles();
    const list = [];
    while (files.hasNext() && list.length < 8) {
      const f = files.next();
      list.push({ name: f.getName(), url: f.getUrl(), mime: f.getMimeType() });
    }
    return jsonOut({ ok: true, files: list, summary: "Found " + list.length + " Drive file(s)." });
  }
  return jsonOut({ ok: false, error: "Unknown Drive action: " + action });
}

function handleCalendar(action, p) {
  const cal = CalendarApp.getDefaultCalendar();
  if (action === "list_today") {
    const now = new Date();
    const start = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 0, 0, 0);
    const end = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 23, 59, 59);
    const events = cal.getEvents(start, end).map(function (ev) {
      return { title: ev.getTitle(), start: ev.getStartTime().toLocaleTimeString(), end: ev.getEndTime().toLocaleTimeString() };
    });
    return jsonOut({ ok: true, events: events, summary: "You have " + events.length + " event(s) today." });
  }
  if (action === "create_event") {
    const title = String(p.title || "AURA Event").trim();
    const startTime = p.start_iso ? new Date(p.start_iso) : new Date(Date.now() + 3600000);
    const endTime = p.end_iso ? new Date(p.end_iso) : new Date(startTime.getTime() + 3600000);
    const ev = cal.createEvent(title, startTime, endTime);
    return jsonOut({ ok: true, summary: "Scheduled '" + ev.getTitle() + "' on Calendar." });
  }
  return jsonOut({ ok: false, error: "Unknown Calendar action: " + action });
}

function handleYouTube(action, p) {
  if (typeof YouTube === "undefined") {
    return jsonOut({
      ok: false,
      error: "Enable 'YouTube Data API v3' under Services (+) in Google Apps Script to use YouTube channel actions."
    });
  }
  if (action === "my_channel") {
    const res = YouTube.Channels.list("snippet,statistics", { mine: true });
    const ch = (res.items && res.items[0]) ? res.items[0] : null;
    if (!ch) return jsonOut({ ok: false, error: "No YouTube channel found on this account." });
    return jsonOut({
      ok: true,
      title: ch.snippet.title,
      subscribers: ch.statistics.subscriberCount,
      views: ch.statistics.viewCount,
      videos: ch.statistics.videoCount,
      summary: ch.snippet.title + ": " + ch.statistics.subscriberCount + " subscribers, " + ch.statistics.viewCount + " views, " + ch.statistics.videoCount + " videos."
    });
  }
  if (action === "search" || action === "recent_videos") {
    const q = String(p.query || "").trim();
    const opts = q ? { q: q, type: "video", maxResults: 5 } : { forMine: true, type: "video", maxResults: 5, order: "date" };
    const res = YouTube.Search.list("snippet", opts);
    const items = (res.items || []).map(function (v) {
      return { title: v.snippet.title, videoId: v.id.videoId, channel: v.snippet.channelTitle };
    });
    return jsonOut({ ok: true, videos: items, summary: "Found " + items.length + " YouTube video(s)." });
  }
  return jsonOut({ ok: false, error: "Unknown YouTube action: " + action });
}

function findOrCreateSpreadsheet(name) {
  const files = DriveApp.getFilesByName(name);
  if (files.hasNext()) return SpreadsheetApp.open(files.next());
  return SpreadsheetApp.create(name);
}

function jsonOut(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}
""".trimIndent()
    }

    fun copyReadyScriptToClipboard(context: Context, token: String): String {
        val ensured = ensureToken(token)
        val script = buildReadyScript(ensured)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("AURA_Workspace_Bridge_GS", script))
        return ensured
    }

    fun openAppsScriptCreatePage(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(APPS_SCRIPT_CREATE_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun grabWebAppUrlFromClipboard(context: Context): String? {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val raw = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        val match = Regex("""https://script\.google\.com/macros/s/[A-Za-z0-9_-]+/exec""").find(raw)
        return match?.value
    }
}
