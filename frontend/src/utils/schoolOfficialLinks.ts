import records from '@/data/schoolOfficialLinks.json'

interface SchoolOfficialSites {
  homepage: string
  admissions: string
  homepageKind: string
  admissionsKind: string
}
const schoolSites: Record<string, SchoolOfficialSites> = records

export function getSchoolOfficialLinks(name?: string) {
  const sites = name ? schoolSites[name] : undefined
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
