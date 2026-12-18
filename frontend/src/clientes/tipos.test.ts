import { describe, expect, it } from 'vitest'
import { formatarTelefone } from './tipos'

describe('formatarTelefone', () => {
  it.each([
    ['1133334444', '(11) 3333-4444'],
    ['11988887777', '(11) 98888-7777'],
    ['5511988887777', '+55 (11) 98888-7777'],
    ['551133334444', '+55 (11) 3333-4444'],
  ])('%s vira %s', (telefone, esperado) => {
    expect(formatarTelefone(telefone)).toBe(esperado)
  })
})
