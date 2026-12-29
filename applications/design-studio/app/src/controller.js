import { STORAGE_KEY, createDocument, saveDocument, serialize, deserialize, exportSvg, undo, redo } from './model.js';

export class DocumentController {
  constructor(document, storage, { state = 'available', rawBytes = null } = {}) {
    this.current = document;
    this.storage = storage;
    this.state = state;
    this.rawBytes = rawBytes;
    this.dirty = false;
    this.preview = null;
    this.stageRenderer = null;
  }
  setStageRenderer(renderer) { this.stageRenderer = renderer; }
  static restore(provider) {
    let storage;
    try {
      storage = typeof provider === 'function' ? provider() : provider;
      const raw = storage.getItem(STORAGE_KEY);
      if (raw === null) return new DocumentController(createDocument(), storage);
      try { return new DocumentController(deserialize(raw), storage); }
      catch { return new DocumentController(createDocument(), storage, { state: 'damaged', rawBytes: raw }); }
    } catch {
      return new DocumentController(createDocument(), null, { state: 'unavailable' });
    }
  }
  get view() { return this.preview || this.current; }
  setPreview(document) { this.preview = document; }
  clearPreview() { this.preview = null; }
  write() {
    if (this.state !== 'available' || !this.storage) return false;
    try { saveDocument(this.storage, this.current); this.dirty = false; return true; }
    catch { this.state = 'unavailable'; return false; }
  }
  apply(document, stageRender) {
    this.clearPreview();
    if (document === this.current) return false;
    serialize(document);
    const staged = (stageRender || this.stageRenderer || (() => {}))(document);
    if (typeof staged === 'function') staged();
    this.current = document;
    if (!this.write()) this.dirty = true;
    return true;
  }
  undo(stageRender) { return this.apply(undo(this.current), stageRender); }
  redo(stageRender) { return this.apply(redo(this.current), stageRender); }
  rawRecovery() { return this.rawBytes; }
  recover(document, confirmAction = () => true, stageRender) {
    const candidate = deserialize(serialize(document));
    if (!confirmAction()) return { accepted: false, reason: 'cancelled' };
    try {
      const staged = (stageRender || this.stageRenderer || (() => {}))(candidate);
      if (typeof staged === 'function') staged();
    } catch {
      return { accepted: false, reason: 'render-failed' };
    }
    this.current = candidate;
    this.preview = null;
    this.dirty = false;
    const saved = this.write();
    if (!saved) this.dirty = true;
    return { accepted: true, saved };
  }
  reset(confirmAction, stageRender) { return this.recover(createDocument(), confirmAction, stageRender); }
  exportJson() { return serialize(this.current); }
  exportSvg() { return exportSvg(this.current); }
}
