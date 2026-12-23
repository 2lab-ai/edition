import { describe, expect, it } from 'vitest'

interface NodeFsLike {
  readFileSync(path: string, encoding: 'utf8'): string
}

interface NodeProcessLike {
  cwd(): string
  getBuiltinModule?(id: string): NodeFsLike | undefined
}

const nodeProcess = (globalThis as { process?: NodeProcessLike }).process
const fs = nodeProcess?.getBuiltinModule?.('node:fs')
const stylesCss =
  fs && nodeProcess
    ? fs.readFileSync(`${nodeProcess.cwd()}/src/styles.css`, 'utf8')
    : ''

interface CssRule {
  selector: string
  atRules: string[]
  declarations: Record<string, string>
  index: number
}

/** Flattens the stylesheet into style rules that know which at-rules wrap them. */
function parseRules(css: string): CssRule[] {
  const source = css.replace(/\/\*[\s\S]*?\*\//g, '')
  const rules: CssRule[] = []
  const stack: string[] = []
  let prelude = ''
  for (const char of source) {
    if (char === '{') {
      stack.push(prelude.trim().replace(/\s+/g, ' '))
      prelude = ''
    } else if (char === '}') {
      const selectorList = stack.pop() ?? ''
      if (!selectorList.startsWith('@')) {
        const declarations = Object.fromEntries(
          prelude
            .split(';')
            .map((line) => line.trim().replace(/\s+/g, ' '))
            .filter(Boolean)
            .map((line) => {
              const colon = line.indexOf(':')
              return [line.slice(0, colon).trim(), line.slice(colon + 1).trim()]
            }),
        )
        for (const selector of selectorList.split(/, (?![^(]*\))/)) {
          rules.push({ selector, atRules: [...stack], declarations, index: rules.length })
        }
      }
      prelude = ''
    } else if (char === ';' && stack.length === 0) {
      prelude = ''
    } else {
      prelude += char
    }
  }
  return rules
}

const FOLD = '[data-device="galaxy-fold8"]'
const DARK = ':root[data-theme="dark"]'
const PORTRAIT = '@media (orientation: portrait)'
const LANDSCAPE = '@media (orientation: landscape)'

const rules = parseRules(stylesCss)
const foldRules = rules.filter((rule) => rule.selector.includes(FOLD))

function declared(selector: string, atRules: string[] = []): Record<string, string> {
  return Object.assign(
    {},
    ...rules
      .filter(
        (rule) =>
          rule.selector === selector &&
          rule.atRules.join() === atRules.join(),
      )
      .map((rule) => rule.declarations),
  ) as Record<string, string>
}

describe('Galaxy Z Fold8 editorial styling', () => {
  it('hangs off the device attribute, never off a width breakpoint', () => {
    expect(foldRules.length).toBeGreaterThan(0)
    const wrapped = foldRules
      .filter((rule) =>
        rule.atRules.some((atRule) => atRule !== PORTRAIT && atRule !== LANDSCAPE),
      )
      .map((rule) => `${rule.atRules.join(' ')} ${rule.selector}`)
    expect(wrapped).toEqual([])
  })

  it('finds its targets by class hook and wins by cascade order', () => {
    for (const rule of foldRules) {
      expect(rule.selector).not.toMatch(/of-type|> (div|span|button)\b/)
      expect(Object.values(rule.declarations).join()).not.toContain('!important')
    }
  })

  it('hides the wordmark everywhere except on the fold layout', () => {
    expect(declared('.edition-wordmark')).toMatchObject({ display: 'none' })
    expect(declared(`${FOLD} .edition-wordmark`)).toMatchObject({
      display: 'block',
    })
  })

  it('puts the lead across 2 columns in portrait and beside 2 columns in landscape', () => {
    const grid = `${FOLD} .edition-topic-grid`
    const lead = `${FOLD} .edition-topic-lead`
    expect(declared(grid)).toMatchObject({
      display: 'grid',
      'grid-template-columns': 'repeat(2, minmax(0, 1fr))',
    })
    expect(declared(lead)).toMatchObject({ 'grid-column': '1 / -1' })
    expect(declared(grid, [LANDSCAPE])).toEqual({
      'grid-template-columns': 'minmax(0, 1.65fr) repeat(2, minmax(0, 1fr))',
    })
    expect(declared(`${lead}:not(:only-child)`, [LANDSCAPE])).toMatchObject({
      'grid-column': 'auto',
      'grid-row': 'span 2',
    })
  })

  it('keeps the phone chrome, tab bar included, at every fold width', () => {
    expect(declared(`${FOLD} .edition-desktop-header`)).toEqual({ display: 'none' })
    expect(declared(`${FOLD} .edition-mobile-chrome`)).toEqual({ display: 'block' })
    expect(declared(`${FOLD} [data-testid="mobile-tab-bar"]`)).toEqual({
      display: 'block',
    })
    expect(declared(`${FOLD} [data-testid="pull-to-refresh"]`)).toEqual({
      display: 'flex',
    })
    expect(declared(`${FOLD} .edition-main`)).toEqual({
      'padding-bottom': 'calc(5.25rem + var(--safe-bottom))',
    })
    expect(declared(`${FOLD} .edition-mobile-toast`)).toEqual({
      bottom: 'calc(4.75rem + var(--safe-bottom))',
    })
  })

  it('makes the library a drawer that is hidden until it is open', () => {
    const drawer = `${FOLD} [data-testid="sidebar"]`
    expect(declared(drawer)).toMatchObject({
      position: 'fixed',
      visibility: 'hidden',
      translate: '-100%',
      // Closing must not animate: the drawer would slide across the page each
      // time the layout replaces the desktop sidebar.
      transition: 'none',
    })
    expect(declared(drawer).width).toContain('20rem')
    expect(declared(`${drawer}[data-open="true"]`)).toMatchObject({
      visibility: 'visible',
      translate: 'none',
    })
    expect(declared(`${FOLD} .edition-sidebar-scrim`)).toEqual({ display: 'block' })
  })

  it('stays a single flow when the browser reports two viewport segments', () => {
    const bookPose = rules.filter((rule) =>
      rule.atRules.includes('@media (horizontal-viewport-segments: 2)'),
    )
    expect(bookPose.length).toBeGreaterThan(0)
    expect(declared(FOLD)).toMatchObject({ display: 'flex' })
    // Same specificity as the book pose rules, so source order decides.
    const lastBookPose = Math.max(...bookPose.map((rule) => rule.index))
    expect(Math.min(...foldRules.map((rule) => rule.index))).toBeGreaterThan(
      lastBookPose,
    )
  })
})

/** Resolves a colour the way the page does: device block, then theme token. */
function resolveColor(value: string, theme: 'light' | 'dark'): string {
  const token = value.match(/^var\((--[a-z0-9-]+)\)$/)?.[1]
  if (!token) return value
  const sources =
    theme === 'dark'
      ? [declared(`${DARK} ${FOLD}`), declared(DARK), declared(FOLD), themeTokens]
      : [declared(FOLD), themeTokens]
  const next = sources.map((source) => source[token]).find(Boolean)
  if (!next) throw new Error(`${token} has no ${theme} value`)
  return resolveColor(next, theme)
}

const themeTokens = Object.fromEntries(
  [
    ...(stylesCss.match(/@theme\s*\{([\s\S]*?)\n\}/)?.[1] ?? '').matchAll(
      /(--color-[a-z0-9-]+):\s*([^;]+);/g,
    ),
  ].map((match) => [match[1], match[2]]),
)

function luminance(hex: string): number {
  const [r, g, b] = [1, 3, 5]
    .map((start) => Number.parseInt(hex.slice(start, start + 2), 16) / 255)
    .map((c) => (c <= 0.04045 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4))
  return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

function contrast(a: string, b: string): number {
  const [light, dark] = [luminance(a), luminance(b)].sort((x, y) => y - x)
  return (light + 0.05) / (dark + 0.05)
}

describe('Galaxy Z Fold8 colours', () => {
  it('takes every colour from a variable, with a dark value for each', () => {
    const literals = foldRules.flatMap((rule) =>
      Object.entries(rule.declarations)
        .filter(([name, value]) => !name.startsWith('--') && /#[0-9a-f]{3}|rgb/i.test(value))
        .map(([name, value]) => `${rule.selector} ${name}: ${value}`),
    )
    expect(literals).toEqual([])

    const light = declared(FOLD)
    const dark = declared(`${DARK} ${FOLD}`)
    const own = Object.keys(light).filter((name) => /^#/.test(light[name]))
    expect(own.length).toBeGreaterThan(0)
    expect(own.filter((name) => !dark[name])).toEqual([])
  })

  it.each(['light', 'dark'] as const)(
    'keeps all fold text at 4.5:1 or better on the %s paper',
    (theme) => {
      const paper = resolveColor('var(--color-canvas)', theme)
      const text = new Set(
        foldRules.map((rule) => rule.declarations.color).filter(Boolean),
      )
      for (const token of ['var(--color-ink)', 'var(--color-muted)', 'var(--fold-red)']) {
        text.add(token)
      }
      for (const value of text) {
        expect(
          contrast(resolveColor(value, theme), paper),
          `${value} on ${paper}`,
        ).toBeGreaterThanOrEqual(4.5)
      }
    },
  )
})
