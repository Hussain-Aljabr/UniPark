/*
 * Admin page guard — include with a plain <script src="/prototype/admin-auth.js"></script>
 * in the <head> of every admin-only page (admin.html, designer.html), before
 * the page's own scripts.
 *
 *  - Hides the page until GET /api/admin/auth/me confirms a valid session;
 *    otherwise redirects to /prototype/admin-login.html?next=<this page>.
 *  - Wraps window.fetch so that if the session expires mid-use, the first
 *    admin API call that comes back 401 sends the user back to the login page.
 *  - Adds "Signed in as …" and a Log out button to the page's #app-header.
 *
 * This is UX only. The real enforcement is server-side in SecurityConfig —
 * deleting this script just gets you a page whose API calls all fail.
 */
(function () {
  "use strict";

  var LOGIN_PAGE = "/prototype/admin-login.html";
  var nativeFetch = window.fetch.bind(window);
  var redirecting = false;

  function goToLogin(reason) {
    if (redirecting) return;
    redirecting = true;
    var next = window.location.pathname + window.location.search;
    var url = LOGIN_PAGE + "?next=" + encodeURIComponent(next) + (reason ? "&reason=" + encodeURIComponent(reason) : "");
    window.location.replace(url);
  }

  function requestUrl(input) {
    if (typeof input === "string") return input;
    if (input && input.url) return input.url;
    return String(input);
  }

  window.fetch = function (input, init) {
    return nativeFetch(input, init).then(function (res) {
      var url = requestUrl(input);
      var isAdminApi = url.indexOf("/api/admin/") !== -1 && url.indexOf("/api/admin/auth/") === -1;
      if (isAdminApi && res.status === 401) {
        goToLogin("expired");
      } else if (isAdminApi && res.status === 403) {
        res.clone().json().then(function (body) {
          if (body && body.error === "password_change_required") goToLogin("password");
        }).catch(function () {});
      }
      return res;
    });
  };

  // Keep the page blank until the session is confirmed, so admin UI never
  // flashes for a logged-out visitor.
  var hideStyle = document.createElement("style");
  hideStyle.textContent = "body{visibility:hidden}";
  document.head.appendChild(hideStyle);

  function addHeaderControls(me) {
    var header = document.getElementById("app-header");
    if (!header) return;

    var who = document.createElement("span");
    who.style.cssText = "color:#fff;font-size:12px;margin-left:14px;white-space:nowrap;";
    who.textContent = "Signed in as " + me.username;

    var btn = document.createElement("button");
    btn.type = "button";
    btn.textContent = "Log out";
    btn.style.cssText = "margin-left:10px;background:transparent;color:#fff;font-size:13px;" +
      "border:1px solid rgba(255,255,255,0.6);padding:5px 10px;border-radius:3px;cursor:pointer;font-family:inherit;";
    btn.addEventListener("click", function () {
      btn.disabled = true;
      nativeFetch("/api/admin/auth/logout", { method: "POST", credentials: "same-origin" })
        .finally(function () { window.location.replace(LOGIN_PAGE + "?reason=logout"); });
    });

    header.appendChild(who);
    header.appendChild(btn);
  }

  nativeFetch("/api/admin/auth/me", { credentials: "same-origin", cache: "no-store" })
    .then(function (res) {
      if (!res.ok) throw new Error("unauthenticated");
      return res.json();
    })
    .then(function (me) {
      if (me.mustChangePassword) {
        goToLogin("password");
        return;
      }
      function reveal() {
        addHeaderControls(me);
        hideStyle.remove();
      }
      if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", reveal);
      } else {
        reveal();
      }
    })
    .catch(function () { goToLogin(); });
})();
