// Never accept a destination from the incoming link or forward the article fragment.
const store = document.getElementById("store");
if (!navigator.language.toLowerCase().startsWith("tr")) {
  document.documentElement.lang = "en";
  store.textContent = "Open in Google Play";
}
if (location.pathname === "/h") location.replace(store.href);
