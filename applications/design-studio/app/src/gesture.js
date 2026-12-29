export function startGesture(pointerId) { return { pointerId }; }
export function gestureMatches(gesture, pointerId) { return Boolean(gesture && gesture.pointerId === pointerId); }
export function clearGesture() { return null; }
