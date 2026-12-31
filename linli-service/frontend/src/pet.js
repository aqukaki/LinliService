import { ref } from 'vue'

export const pets = [
  { id: 'cat', name: '小橘猫', short: '小橘', label: '猫咪', color: '#ffb357' },
  { id: 'dog', name: '小黄狗', short: '小黄', label: '狗狗', color: '#ffce74' },
  { id: 'parrot', name: '小鹦鹉', short: '小鹦', label: '鹦鹉', color: '#ffdc67' },
  { id: 'hamster', name: '小仓鼠', short: '小仓', label: '仓鼠', color: '#edaa71' },
]
const key = 'linli.pet'
let saved
try {
  saved = localStorage.getItem(key)
} catch {}
export const pet = ref(pets.some((p) => p.id === saved) ? saved : 'cat')

function apply() {
  document.documentElement.dataset.pet = pet.value
}
apply()

export function setPet(id) {
  if (!pets.some((p) => p.id === id)) return
  pet.value = id
  apply()
  try {
    localStorage.setItem(key, id)
  } catch {}
}
