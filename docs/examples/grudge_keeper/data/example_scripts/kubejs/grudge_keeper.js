// What the two features of the Grudge Keeper do. The file grudge_keeper.json says what players read about them.

// The button "Hold a Grudge"
TTRPG.onPower('hold_grudge', use => {
  let target = use.hero.target(16)
  if (target == null) use.refuse('Look at an enemy.')
  if (!use.hero.spend('grudges', 1)) use.refuse('No grudges left. Take a Long Rest.')
  TTRPG.mark(target, 'grudge', 60, use.hero.player.id)
  use.say('I will remember you')
})

function holdsGrudge(player, target) {
  return TTRPG.isMarked(target, 'grudge') && TTRPG.markPower(target, 'grudge') == player.id
}

TTRPG.onHit('hold_grudge', hit => {
  if (!holdsGrudge(hit.hero.player, hit.target)) return
  hit.addDamage(hit.hero.roll('1d6'))
  hit.note('Grudge')
})

TTRPG.onKill('hold_grudge', kill => {
  if (holdsGrudge(kill.hero.player, kill.target)) kill.hero.regain('grudges', 1)
})

// "Face Me": asks about every blow, also those between others
TTRPG.onAnyBlow(blow => {
  TTRPG.heroesNear(blow.attacker, 16).forEach(hero => {
    if (hero.has('face_me') && hero.player != blow.target && holdsGrudge(hero.player, blow.attacker)) blow.disadvantage()
  })
})
