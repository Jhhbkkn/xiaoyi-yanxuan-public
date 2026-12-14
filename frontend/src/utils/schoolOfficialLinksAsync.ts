export interface SchoolOfficialLink {
  label: string
  url: string
  title: string
}

interface SchoolOfficialSites {
  homepage: string
  admissions: string
  homepageKind: string
  admissionsKind: string
}

let cachedSites: Promise<Record<string, SchoolOfficialSites>> | null = null

export function formatSchoolOfficialLinks(name: string, sites?: SchoolOfficialSites): SchoolOfficialLink[] {
  if (!sites) return []
  return [
    {
      label: sites.homepageKind === 'chsi' ? '官方主页' : '学校官网',
      url: sites.homepage,
      title: sites.homepageKind === 'chsi'
        ? `${name}在中国研招网的官方主页（在新标签页打开）`
        : `${name}官网（在新标签页打开）`,
    },
    {
      label: '研招网',
      url: sites.admissions,
      title: sites.admissionsKind === 'chsi'
        ? `${name}在中国研招网的招生信息（在新标签页打开）`
        : `${name}研究生招生信息（在新标签页打开）`,
    },
  ]
}

export async function loadSchoolOfficialLinks(name?: string): Promise<SchoolOfficialLink[]> {
  if (!name) return []
  if (!cachedSites) {
    cachedSites = import('@/data/schoolOfficialLinks.json').then(
      (mod) => (mod.default ?? mod) as Record<string, SchoolOfficialSites>,
    )
  }
  const map = await cachedSites
  return formatSchoolOfficialLinks(name, map[name])
}
