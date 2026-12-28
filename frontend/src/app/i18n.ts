import i18n from 'i18next'
import { initReactI18next } from 'react-i18next'
import en from '../locales/en.json'
import ptAO from '../locales/pt-AO.json'

const LANGUAGE_KEY = 'kubatastay.language'
const LANGUAGES = ['pt-AO', 'en']

function savedLanguage() {
  const saved = localStorage.getItem(LANGUAGE_KEY)
  return saved && LANGUAGES.includes(saved) ? saved : null
}

/** Changes the language of the site, also for the next visits in this browser. */
export function chooseLanguage(language: string) {
  localStorage.setItem(LANGUAGE_KEY, language)
  return i18n.changeLanguage(language)
}

// Screen readers and translators go by the language of the page
i18n.on('languageChanged', (language) => { document.documentElement.lang = language })

// Portuguese (Angola) first, English second.
void i18n.use(initReactI18next).init({
  resources: {
    'pt-AO': { translation: ptAO },
    en: { translation: en },
  },
  lng: savedLanguage() ?? 'pt-AO',
  fallbackLng: 'pt-AO',
  interpolation: { escapeValue: false },
})

export default i18n
