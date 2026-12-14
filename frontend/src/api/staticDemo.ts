import type { PreviewField, PreviewSchool, SchoolPage, SchoolSupplement } from './preview'

export const staticDemo = import.meta.env.VITE_STATIC_DEMO === 'true'
export const emptySupplement: SchoolSupplement = { annual: [], rules: [], finance: [], transfers: [] }

export const schools: PreviewSchool[] = [
  ['星湾理工学院（演示）', '江苏', '南京', '计算机学院', '星湾校区', 'DEMO-XW-01', 302, 311, 32, 24, 26],
  ['云桥科技学院（演示）', '浙江', '杭州', '信息工程学院', '云桥校区', 'DEMO-YQ-01', 298, 305, 45, 34, 36],
].map(([name, province, city, college, campus, id, ...values]) => {
  const labels = ['24复试线', '25复试线', '25复试人数', '25录取人数', '26拟招生人数']
  const fields = Object.fromEntries(labels.map((label, index): [string, PreviewField] =>
    [label, { raw: String(values[index]), shared: null }]))
  return {
    name: String(name), province: String(province), city: String(city), is985: false,
    colleges: [{ name: String(college), campus: String(campus), majors: [{
      id: String(id), code: '085404', name: '计算机技术', degree: '专硕', publicSubject: '政治、英语二、数学二',
      subject: '408', subjectName: '计算机学科专业基础', subjectBasis: '合成演示数据', subjectYear: 2026, fields,
    }] }],
  }
})

export function demoSchoolPage(page: number, keyword: string, province: string, sort: string, category: string): SchoolPage {
  const query = keyword.trim().toLowerCase()
  const matches = schools.filter(school =>
    (!province || school.province === province)
    && (!category || category === 'double-non')
    && [school.name, school.city, school.province, '计算机技术', '085404', '408'].some(value => value?.toLowerCase().includes(query)))
  matches.sort((a, b) => sort === 'province'
    ? (a.province || '').localeCompare(b.province || '', 'zh-CN')
    : a.name.localeCompare(b.name, 'zh-CN'))
  const size = 8
  return { records: matches.slice((page - 1) * size, page * size).map(school => ({
    ...school, collegeCount: school.colleges.length,
    majorCount: school.colleges.reduce((count, college) => count + college.majors.length, 0),
  })), total: matches.length, page, size, pages: Math.ceil(matches.length / size) }
}
