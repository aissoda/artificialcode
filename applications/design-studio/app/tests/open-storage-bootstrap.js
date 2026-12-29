const records = new Map();
let writes = 0;
window.__OPEN_STUDIO_MEMORY_STORAGE__ = Object.freeze({
  getItem(key) { return records.has(key) ? records.get(key) : null; },
  setItem(key, value) { writes++; records.set(key, String(value)); },
  removeItem(key) { records.delete(key); },
  get writes() { return writes; },
  snapshot() { return new Map(records); }
});
window.__isolatedAutosave = {
  get writes() { return writes; },
  get value() { return records.get('design-studio.document.v1') ?? null; }
};
