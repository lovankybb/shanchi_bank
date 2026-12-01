const dirtyState = new WeakMap<HTMLElement, { hasInteracted: boolean; hasBlurred: boolean }>();
const flagged = new WeakSet<HTMLElement>();
const announced = new WeakSet<HTMLElement>();

let announcerEl: HTMLDivElement | null = null;
let announceTimer: number | undefined;
let announcedField: HTMLElement | null = null;

function getAnnouncer(): HTMLDivElement {
  if (!announcerEl) {
    announcerEl = document.createElement('div');
    announcerEl.setAttribute('aria-live', 'polite');
    announcerEl.className = 'sr-only';
    document.body.append(announcerEl);
  }
  return announcerEl;
}

function linkError(el: HTMLElement, shown: boolean): void {
  const errorId = el.dataset.error;
  if (!errorId) return;
  const ids = (el.getAttribute('aria-describedby') || '')
    .split(/\s+/)
    .filter((id) => id && id !== errorId);
  if (shown) ids.push(errorId);
  if (ids.length) {
    el.setAttribute('aria-describedby', ids.join(' '));
  } else {
    el.removeAttribute('aria-describedby');
  }
}

function spokenText(node: HTMLElement): string {
  const copy = node.cloneNode(true) as HTMLElement;
  copy.querySelectorAll('[aria-hidden="true"]').forEach((n) => n.remove());
  copy.querySelectorAll('[role="img"][aria-label]').forEach((n) => {
    n.replaceWith(`${n.getAttribute('aria-label')}: `);
  });
  return (copy.textContent || '').replace(/\s+/g, ' ').trim();
}

function announceError(el: HTMLInputElement): void {
  const errorId = el.dataset.error;
  if (!errorId) return;
  const errorNode = document.getElementById(errorId);
  if (!errorNode) return;
  const label = el.labels?.[0] ? `${spokenText(el.labels[0])}: ` : '';
  const announcer = getAnnouncer();
  window.clearTimeout(announceTimer);
  announcer.textContent = '';
  announcedField = el;
  announceTimer = window.setTimeout(() => {
    announcer.textContent = label + spokenText(errorNode);
  }, 500);
}

/**
 * Synchronizes a single form control's aria-invalid and aria-describedby state
 * with native :user-invalid, fallback interaction state, and server field errors.
 */
export function syncControlAria(target: EventTarget | null, announce = false): void {
  if (!(target instanceof HTMLInputElement || target instanceof HTMLSelectElement || target instanceof HTMLTextAreaElement)) {
    return;
  }

  const supportsUserInvalid = typeof CSS !== 'undefined' && CSS.supports('selector(:user-invalid)');
  const hasServerInvalid = target.hasAttribute('data-server-invalid');

  let invalid = hasServerInvalid;
  if (!hasServerInvalid) {
    if (supportsUserInvalid) {
      invalid = target.matches(':user-invalid');
    } else {
      const state = dirtyState.get(target);
      if (state?.hasInteracted && state.hasBlurred) {
        invalid = !target.validity.valid;
        target.classList.toggle('user-invalid-fallback', invalid);
        target.classList.toggle('user-valid-fallback', !invalid);
      }
    }
  }

  if (invalid) {
    if (announce && target instanceof HTMLInputElement && !announced.has(target)) {
      announceError(target);
      announced.add(target);
    }
    target.setAttribute('aria-invalid', 'true');
    linkError(target, true);
    flagged.add(target);
  } else if (flagged.has(target) || target.getAttribute('aria-invalid') !== 'true') {
    target.setAttribute('aria-invalid', 'false');
    linkError(target, false);
    flagged.delete(target);
    announced.delete(target);
    if (announcedField === target && announcerEl) {
      window.clearTimeout(announceTimer);
      announcerEl.textContent = '';
    }
  }
}

export function attachAccessibleValidation(form: HTMLFormElement): () => void {
  const supportsUserInvalid = typeof CSS !== 'undefined' && CSS.supports('selector(:user-invalid)');

  form.querySelectorAll('input, select, textarea').forEach((el) => syncControlAria(el));

  const onBlur = (e: Event) => {
    if (!supportsUserInvalid && e.target instanceof HTMLElement) {
      const s = dirtyState.get(e.target) || { hasInteracted: false, hasBlurred: false };
      s.hasBlurred = true;
      dirtyState.set(e.target, s);
    }
    syncControlAria(e.target, true);
  };

  const onInput = (e: Event) => {
    if (!supportsUserInvalid && e.target instanceof HTMLElement) {
      const s = dirtyState.get(e.target) || { hasInteracted: false, hasBlurred: false };
      s.hasInteracted = true;
      dirtyState.set(e.target, s);
    }
    if (e.target instanceof HTMLElement && e.target.hasAttribute('aria-invalid')) {
      syncControlAria(e.target, false);
    }
  };

  const onChange = (e: Event) => syncControlAria(e.target, true);

  const onInvalid = (e: Event) => {
    if (e.target instanceof HTMLElement) {
      if (!supportsUserInvalid) {
        dirtyState.set(e.target, { hasInteracted: true, hasBlurred: true });
      }
      announced.add(e.target);
    }
    syncControlAria(e.target, false);
  };

  const onReset = () => {
    window.setTimeout(() => {
      Array.from(form.elements).forEach((el) => {
        if (el instanceof HTMLElement) {
          dirtyState.delete(el);
          el.classList.remove('user-invalid-fallback', 'user-valid-fallback');
          syncControlAria(el, false);
        }
      });
    });
  };

  form.addEventListener('blur', onBlur, true);
  form.addEventListener('input', onInput);
  form.addEventListener('change', onChange, true);
  form.addEventListener('invalid', onInvalid, true);
  form.addEventListener('reset', onReset, true);

  return () => {
    form.removeEventListener('blur', onBlur, true);
    form.removeEventListener('input', onInput);
    form.removeEventListener('change', onChange, true);
    form.removeEventListener('invalid', onInvalid, true);
    form.removeEventListener('reset', onReset, true);
  };
}

/**
 * Checks native form validity and focuses the first invalid control on failure.
 */
export function validateFormOrFocusFirst(form: HTMLFormElement): boolean {
  if (form.checkValidity()) return true;
  const firstInvalid = form.querySelector(':invalid');
  if (firstInvalid instanceof HTMLElement) {
    firstInvalid.focus();
  }
  return false;
}

/**
 * Focuses the first form control matching a server-returned fieldErrors key.
 */
export function focusFirstServerErrorField(
  form: HTMLFormElement | null,
  fieldErrors: Record<string, string>,
): void {
  if (!form) return;
  const keys = Object.keys(fieldErrors);
  if (keys.length === 0) return;

  window.requestAnimationFrame(() => {
    for (const key of keys) {
      const byDataField = form.querySelector(`[data-field="${CSS.escape(key)}"]`);
      if (byDataField instanceof HTMLElement) {
        byDataField.focus();
        return;
      }
      const byName = form.querySelector(`[name="${CSS.escape(key)}"]`);
      if (byName instanceof HTMLElement) {
        byName.focus();
        return;
      }
    }
  });
}
