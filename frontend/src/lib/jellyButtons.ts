type Sample = { value: number; velocity: number }
type Motion = {
  animation: Animation
  sample: (seconds: number) => Sample
  source: string | null
}

const PRESS_SECONDS = 0.1
const RELEASE_SECONDS = 1.1
const DAMPING = 12
const STIFFNESS = 300
const MASS = 1
const SELECTOR = [
  'button', '[data-slot="button"]', '[data-jelly="true"]',
  'a.hero-button', 'a.nav-login', 'a.primary-button', 'a.secondary-button',
  'a.compare-primary', 'a.compare-secondary',
].join(',')

// One scalar keeps the horizontal and vertical squash exactly opposite.
function spring(initial: Sample, seconds: number): Sample {
  const decay = DAMPING / (2 * MASS)
  const frequency = Math.sqrt(STIFFNESS / MASS - decay ** 2)
  const a = initial.value
  const b = (initial.velocity + decay * a) / frequency
  const wave = a * Math.cos(frequency * seconds) + b * Math.sin(frequency * seconds)
  const envelope = Math.exp(-decay * seconds)
  return {
    value: envelope * wave,
    velocity: envelope * (
      -decay * wave - a * frequency * Math.sin(frequency * seconds)
      + b * frequency * Math.cos(frequency * seconds)
    ),
  }
}

/** Delegation also covers buttons inside route views and teleported dialogs. */
export function installJellyButtons() {
  const motions = new Map<HTMLElement, Motion>()
  const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)')

  function findButton(target: EventTarget | null) {
    const element = target instanceof Element ? target.closest<HTMLElement>(SELECTOR) : null
    if (!element || element.closest('[data-jelly="false"], [inert]')
      || element.matches(':disabled, [disabled], [aria-disabled="true"]')) return null
    return element
  }

  function animate(element: HTMLElement, pressed: boolean, source: string | null) {
    const previous = motions.get(element)
    const initial = previous
      ? previous.sample(Number(previous.animation.currentTime ?? 0) / 1000)
      : { value: 0, velocity: 0 }
    previous?.animation.cancel()

    const duration = pressed ? PRESS_SECONDS : RELEASE_SECONDS
    const sample = pressed
      ? (seconds: number): Sample => {
        const progress = Math.min(1, Math.max(0, seconds / PRESS_SECONDS))
        return {
          value: initial.value + (1 - initial.value) * (1 - (1 - progress) ** 3),
          velocity: (1 - initial.value) * 3 * (1 - progress) ** 2 / PRESS_SECONDS,
        }
      }
      : (seconds: number): Sample => spring(initial, seconds)

    const frames = Math.ceil(duration * 120)
    const keyframes = Array.from({ length: frames + 1 }, (_, index) => {
      const value = !pressed && index === frames ? 0 : sample(duration * index / frames).value
      return { offset: index / frames, transform: `scale(${1 + 0.15 * value}, ${1 - 0.15 * value})` }
    })
    // Add to the existing hover/position transform instead of replacing it.
    const animation = element.animate(keyframes, {
      duration: duration * 1000, easing: 'linear', fill: 'forwards', composite: 'add',
    })
    motions.set(element, { animation, sample, source })
    if (!pressed) {
      animation.onfinish = () => {
        if (motions.get(element)?.animation !== animation) return
        animation.cancel()
        motions.delete(element)
      }
    }
  }

  function press(element: HTMLElement, source: string) {
    if (reducedMotion.matches || typeof element.animate !== 'function'
      || motions.get(element)?.source) return
    animate(element, true, source)
  }

  function release(source?: string) {
    for (const [element, motion] of motions) {
      if (motion.source && (!source || motion.source === source)) animate(element, false, null)
    }
  }

  function pointerDown(event: PointerEvent) {
    if (event.button !== 0 || !event.isPrimary) return
    const element = findButton(event.target)
    if (element) press(element, `pointer:${event.pointerId}`)
  }
  function pointerUp(event: PointerEvent) { release(`pointer:${event.pointerId}`) }
  function keyDown(event: KeyboardEvent) {
    if (event.repeat || (event.key !== ' ' && event.key !== 'Enter')) return
    const element = findButton(event.target)
    if (!element || (event.key === ' ' && element.matches('a[href]'))) return
    // Do not animate a button wrapper when typing in a nested editable field.
    if (event.target instanceof Element && event.target.closest('input, textarea, select, [contenteditable]')) return
    press(element, `key:${event.key}`)
  }
  function keyUp(event: KeyboardEvent) { release(`key:${event.key}`) }
  function focusOut(event: FocusEvent) {
    const element = event.target instanceof HTMLElement ? event.target : null
    const source = element && motions.get(element)?.source
    if (source?.startsWith('key:')) release(source)
  }
  function reset() {
    for (const motion of motions.values()) motion.animation.cancel()
    motions.clear()
  }
  function visibilityChange() { if (document.hidden) reset() }
  function windowBlur() { release() }

  document.addEventListener('pointerdown', pointerDown, true)
  window.addEventListener('pointerup', pointerUp, true)
  window.addEventListener('pointercancel', pointerUp, true)
  document.addEventListener('keydown', keyDown, true)
  window.addEventListener('keyup', keyUp, true)
  document.addEventListener('focusout', focusOut, true)
  window.addEventListener('blur', windowBlur)
  document.addEventListener('visibilitychange', visibilityChange)
  reducedMotion.addEventListener('change', reset)

  return () => {
    reset()
    document.removeEventListener('pointerdown', pointerDown, true)
    window.removeEventListener('pointerup', pointerUp, true)
    window.removeEventListener('pointercancel', pointerUp, true)
    document.removeEventListener('keydown', keyDown, true)
    window.removeEventListener('keyup', keyUp, true)
    document.removeEventListener('focusout', focusOut, true)
    window.removeEventListener('blur', windowBlur)
    document.removeEventListener('visibilitychange', visibilityChange)
    reducedMotion.removeEventListener('change', reset)
  }
}
