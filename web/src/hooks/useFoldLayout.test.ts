import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { isFoldModel, isFoldUserAgent, useFoldLayout } from './useFoldLayout'

const chrome = (device: string): string =>
  `Mozilla/5.0 (Linux; Android 16; ${device}) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/143.0.0.0 Mobile Safari/537.36`

const REDUCED_UA = chrome('K')
const FOLD_UA = chrome('SM-F971N')
const SHELL_UA = `${REDUCED_UA} EditionFold/1`
const IPAD_UA =
  'Mozilla/5.0 (iPad; CPU OS 19_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/19.0 Mobile/15E148 Safari/604.1'

describe('isFoldUserAgent', () => {
  it.each([
    ['Fold8', FOLD_UA],
    ['Fold8 Ultra', chrome('SM-F976B')],
    ['Samsung Internet', chrome('SAMSUNG SM-F971N')],
    ['the Android shell token', SHELL_UA],
  ])('accepts %s', (_name, ua) => {
    expect(isFoldUserAgent(ua)).toBe(true)
  })

  it.each([
    ['a reduced Chrome UA', REDUCED_UA],
    ['an iPad', IPAD_UA],
    ['a Pixel', chrome('Pixel 10 Pro Fold')],
    ['a Galaxy S', chrome('SM-S938N')],
    ['a Galaxy Flip', chrome('SM-F766N')],
    ['an empty UA', ''],
  ])('rejects %s', (_name, ua) => {
    expect(isFoldUserAgent(ua)).toBe(false)
  })
})

describe('isFoldModel', () => {
  it.each(['SM-F971N', 'SM-F976B', 'SM-F966N'])('accepts %s', (model) => {
    expect(isFoldModel(model)).toBe(true)
  })

  it.each(['', 'K', 'SM-S938N', 'SM-F766N', 'SM-X930', 'Pixel 10', 'XSM-F971N'])(
    'rejects %j',
    (model) => {
      expect(isFoldModel(model)).toBe(false)
    },
  )
})

// CSS px. The inner sizes are the emulator's; the cover is 1248 x 1972 px at 420 dpi.
const INNER_PORTRAIT = [704, 933] as const
const INNER_LANDSCAPE = [933, 704] as const
const COVER_PORTRAIT = [475, 751] as const
const COVER_LANDSCAPE = [751, 475] as const
const IPAD = [820, 1180] as const

let viewport: { width: number; height: number }
let mediaListeners: Set<() => void>

/** Evaluates the min-width / min-height features against the current viewport. */
function matchesViewport(query: string): boolean {
  return [...query.matchAll(/\(min-(width|height):\s*(\d+)px\)/g)].every(
    ([, feature, px]) => viewport[feature as 'width' | 'height'] >= Number(px),
  )
}

function setViewport([width, height]: readonly [number, number]): void {
  viewport = { width, height }
}

function resizeTo(size: readonly [number, number]): void {
  act(() => {
    setViewport(size)
    for (const listener of [...mediaListeners]) listener()
  })
}

function stubNavigator(userAgent: string, userAgentData?: unknown): void {
  vi.spyOn(window.navigator, 'userAgent', 'get').mockReturnValue(userAgent)
  if (userAgentData !== undefined) {
    Object.defineProperty(window.navigator, 'userAgentData', {
      configurable: true,
      value: userAgentData,
    })
  }
}

async function settle(): Promise<void> {
  await act(async () => {
    await Promise.resolve()
  })
}

describe('useFoldLayout', () => {
  beforeEach(() => {
    mediaListeners = new Set()
    setViewport(INNER_PORTRAIT)
    vi.stubGlobal('matchMedia', (query: string) => ({
      get matches() {
        return matchesViewport(query)
      },
      media: query,
      addEventListener: (_type: string, listener: () => void) =>
        mediaListeners.add(listener),
      removeEventListener: (_type: string, listener: () => void) =>
        mediaListeners.delete(listener),
    }))
  })

  afterEach(() => {
    vi.unstubAllGlobals()
    vi.restoreAllMocks()
    Reflect.deleteProperty(window.navigator, 'userAgentData')
  })

  it.each([
    ['616 px portrait', [616, 760]],
    ['704 px portrait', INNER_PORTRAIT],
    ['860 px portrait', [860, 1140]],
    ['816 px landscape', [816, 560]],
    ['933 px landscape', INNER_LANDSCAPE],
    ['1113 px landscape', [1113, 800]],
  ] as const)('is on for the inner display at %s', (_name, size) => {
    stubNavigator(FOLD_UA)
    setViewport(size)
    const { result } = renderHook(() => useFoldLayout())
    expect(result.current).toBe(true)
  })

  it.each([
    ['portrait', COVER_PORTRAIT],
    ['landscape', COVER_LANDSCAPE],
  ])('is off on the cover display in %s', (_name, size) => {
    stubNavigator(SHELL_UA)
    setViewport(size)
    const { result } = renderHook(() => useFoldLayout())
    expect(result.current).toBe(false)
  })

  it('follows the device through unfold, rotate and fold without a remount', () => {
    stubNavigator(SHELL_UA)
    setViewport(COVER_PORTRAIT)
    const { result } = renderHook(() => useFoldLayout())
    expect(result.current).toBe(false)

    resizeTo(INNER_PORTRAIT)
    expect(result.current).toBe(true)
    resizeTo(INNER_LANDSCAPE)
    expect(result.current).toBe(true)
    resizeTo(COVER_PORTRAIT)
    expect(result.current).toBe(false)
  })

  it('stays off on an iPad, whatever its size', async () => {
    stubNavigator(IPAD_UA)
    setViewport(IPAD)
    const { result } = renderHook(() => useFoldLayout())
    await settle()
    expect(result.current).toBe(false)
  })

  it('reads the model from UA Client Hints when Chrome hides it, once', async () => {
    const getHighEntropyValues = vi.fn().mockResolvedValue({ model: 'SM-F971N' })
    stubNavigator(REDUCED_UA, { getHighEntropyValues })
    const { result } = renderHook(() => useFoldLayout())
    expect(result.current).toBe(false)

    await settle()
    expect(result.current).toBe(true)

    resizeTo(COVER_PORTRAIT)
    resizeTo(INNER_LANDSCAPE)
    expect(result.current).toBe(true)
    expect(getHighEntropyValues).toHaveBeenCalledTimes(1)
    expect(getHighEntropyValues).toHaveBeenCalledWith(['model'])
  })

  it('does not ask for the model when the UA already names the device', async () => {
    const getHighEntropyValues = vi.fn().mockResolvedValue({ model: 'SM-F971N' })
    stubNavigator(FOLD_UA, { getHighEntropyValues })
    renderHook(() => useFoldLayout())
    await settle()
    expect(getHighEntropyValues).not.toHaveBeenCalled()
  })

  it.each([
    ['another model', () => Promise.resolve({ model: 'Pixel 10' })],
    ['no model', () => Promise.resolve({})],
    ['a rejection', () => Promise.reject(new Error('NotAllowedError'))],
    [
      'a synchronous throw',
      () => {
        throw new Error('blocked')
      },
    ],
  ])('stays off when the hints give %s', async (_name, getHighEntropyValues) => {
    stubNavigator(REDUCED_UA, { getHighEntropyValues })
    const { result } = renderHook(() => useFoldLayout())
    await settle()
    expect(result.current).toBe(false)
  })

  it('stays off when the browser has no hints API or an incomplete one', async () => {
    stubNavigator(REDUCED_UA)
    const { result, unmount } = renderHook(() => useFoldLayout())
    await settle()
    expect(result.current).toBe(false)
    unmount()

    stubNavigator(REDUCED_UA, {})
    const incomplete = renderHook(() => useFoldLayout())
    await settle()
    expect(incomplete.result.current).toBe(false)
  })

  it('does not act on an answer that arrives after unmount', async () => {
    const readModel = vi.fn(() => 'SM-F971N')
    let answer: (hints: object) => void = () => {}
    stubNavigator(REDUCED_UA, {
      getHighEntropyValues: () =>
        new Promise((resolve) => {
          answer = resolve
        }),
    })
    const { unmount } = renderHook(() => useFoldLayout())
    unmount()
    answer({
      get model() {
        return readModel()
      },
    })
    await settle()
    expect(readModel).not.toHaveBeenCalled()
  })
})
