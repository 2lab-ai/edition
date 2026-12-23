import { useEffect, useState } from 'react'
import { useMediaQuery } from './useMediaQuery'

/**
 * The short side is at least 616px on the inner displays and at most 568px on the covers.
 * Height is taken from the screen: the page gets as low as 300px while the keyboard is open, and
 * losing the layout then would hide the search field that is being typed in.
 */
const INNER_DISPLAY_QUERY = '(min-width: 600px) and (min-device-height: 600px)'

/** Missing from TypeScript's DOM library. Chromium only, secure contexts only. */
interface UserAgentData {
  getHighEntropyValues?: (hints: string[]) => Promise<DeviceHints>
}

interface DeviceHints {
  model?: string
}

/** `EditionFold/` is added by the Android shell on devices with a hinge. */
export function isFoldUserAgent(ua: string): boolean {
  return /\b(?:EditionFold\/|SM-F9\d\d)/.test(ua)
}

/** Samsung sells its book-style foldables as SM-F9xx and the Flip as SM-F7xx. */
export function isFoldModel(model: string): boolean {
  return /^SM-F9\d\d/.test(model)
}

/** Chrome reports every phone as "K" in the UA and names the model only on request. */
async function requestDeviceHints(): Promise<DeviceHints | undefined> {
  try {
    const { userAgentData } = navigator as { userAgentData?: UserAgentData }
    return await userAgentData?.getHighEntropyValues?.(['model'])
  } catch {
    return undefined
  }
}

/**
 * True while a book-style foldable shows Edition on its inner display.
 *
 * Size alone cannot decide this: a 4:3 iPad has the same shape, so an
 * unidentified device keeps the regular layout.
 */
export function useFoldLayout(): boolean {
  const [isFold, setIsFold] = useState(() => isFoldUserAgent(navigator.userAgent))
  const isInnerDisplay = useMediaQuery(INNER_DISPLAY_QUERY)

  useEffect(() => {
    if (isFold) return
    let mounted = true
    void requestDeviceHints().then((hints) => {
      if (mounted && isFoldModel(hints?.model ?? '')) setIsFold(true)
    })
    return () => {
      mounted = false
    }
  }, [isFold])

  return isFold && isInnerDisplay
}
