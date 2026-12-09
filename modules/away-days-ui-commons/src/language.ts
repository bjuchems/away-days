export type Language = 'de' | 'en';

export function supportedLanguage(tag: unknown): Language | undefined {
  const language = typeof tag === 'string' ? tag.split('-')[0].toLowerCase() : undefined;
  return language === 'de' || language === 'en' ? language : undefined;
}

export function browserLanguage(): Language {
  for (const tag of navigator.languages?.length ? navigator.languages : [navigator.language]) {
    const language = supportedLanguage(tag);
    if (language) return language;
  }
  return 'de';
}
