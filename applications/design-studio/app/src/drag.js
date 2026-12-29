import { isLayoutManaged, moveObject } from './model.js';

export function beginDrag(document, id, x, y) {
  return { document, id, startX: x, startY: y, dx: 0, dy: 0 };
}
export function updateDrag(state, x, y, scaleX, scaleY) {
  return { ...state, dx: (x - state.startX) * scaleX, dy: (y - state.startY) * scaleY };
}
export function finishDrag(state, cancelled = false) {
  if (cancelled || isLayoutManaged(state.document, state.id) || (state.dx === 0 && state.dy === 0)) return state.document;
  return moveObject(state.document, state.id, state.dx, state.dy);
}
