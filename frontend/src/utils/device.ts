const DEVICE_ID_STORAGE_KEY = 'shanchi_device_id';

function generateDeviceId(): string {
  const randomPart =
    typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID().slice(0, 12)
      : Math.random().toString(36).slice(2, 14);
  return `web-${randomPart}`;
}

export function getOrCreateDeviceId(): string {
  const existing = localStorage.getItem(DEVICE_ID_STORAGE_KEY);
  if (existing && existing.length >= 4) {
    return existing;
  }
  const created = generateDeviceId();
  localStorage.setItem(DEVICE_ID_STORAGE_KEY, created);
  return created;
}

export function rotateSimulatedDeviceId(): string {
  const created = generateDeviceId();
  localStorage.setItem(DEVICE_ID_STORAGE_KEY, created);
  return created;
}

export function getReadableDeviceName(): string {
  const ua = navigator.userAgent;
  if (ua.includes('Edg/')) return 'Edge Web Browser';
  if (ua.includes('Chrome/')) return 'Chrome Web Browser';
  if (ua.includes('Firefox/')) return 'Firefox Web Browser';
  if (ua.includes('Safari/')) return 'Safari Web Browser';
  return 'Không xác định';
}
