import namibe from '../../assets/places/namibe.webp'
import namibePhone from '../../assets/places/namibe-phone.webp'
import kalandula from '../../assets/places/kalandula.webp'
import kalandulaPhone from '../../assets/places/kalandula-phone.webp'
import leba from '../../assets/places/serra-da-leba.webp'
import lebaPhone from '../../assets/places/serra-da-leba-phone.webp'
import lua from '../../assets/places/miradouro-da-lua.webp'
import luaPhone from '../../assets/places/miradouro-da-lua-phone.webp'
import pedras from '../../assets/places/pedras-negras.webp'
import pedrasPhone from '../../assets/places/pedras-negras-phone.webp'

export interface Place {
  /** Its name and province are in the translations, under places. */
  key: 'leba' | 'kalandula' | 'lua' | 'pedras' | 'namibe'
  wide: string
  phone: string
  /** Which part stays in view when the photo is cut to fit. */
  position: string
  /** How dark the top must be for white text: 1 for a white sky, less for a photo that is dark already. */
  fade: number
  /** The licences ask for these to be shown with the photo. See assets/places/CREDITS.md. */
  by: string
  license: string
  source: string
}

export const PLACES: Place[] = [
  {
    key: 'leba', wide: leba, phone: lebaPhone, position: '50% 62%', fade: 0.9,
    by: 'Valmir144', license: 'CC BY-SA 4.0', source: 'https://commons.wikimedia.org/wiki/File:Serra_da_Leba-Road.jpg',
  },
  {
    key: 'kalandula', wide: kalandula, phone: kalandulaPhone, position: '50% 12%', fade: 0.86,
    by: 'Paulo César Santos', license: 'CC0', source: 'https://commons.wikimedia.org/wiki/File:Kalandula_waterfalls_of_the_Lucala-River_in_Malange,_Angola.JPG',
  },
  {
    key: 'lua', wide: lua, phone: luaPhone, position: '50% 20%', fade: 1,
    by: 'Paulo César Santos', license: 'CC0', source: 'https://commons.wikimedia.org/wiki/File:Miradouro_da_Lua_(Angola).jpg',
  },
  {
    key: 'pedras', wide: pedras, phone: pedrasPhone, position: '50% 25%', fade: 1,
    by: 'Paulo César Santos', license: 'CC0', source: 'https://commons.wikimedia.org/wiki/File:Pungo_Andongo,_Malange,_Angola.JPG',
  },
  {
    key: 'namibe', wide: namibe, phone: namibePhone, position: '50% 70%', fade: 0.94,
    by: 'Edward Middleton', license: 'CC BY-SA 4.0', source: 'https://commons.wikimedia.org/wiki/File:Lake_Arko_-_Flinsone_Valley.jpg',
  },
]

export const LICENSES: Record<string, string> = {
  'CC BY-SA 4.0': 'https://creativecommons.org/licenses/by-sa/4.0/deed.pt',
  CC0: 'https://creativecommons.org/publicdomain/zero/1.0/deed.pt',
}
