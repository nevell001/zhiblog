<template>
  <BlogLayout>
    <div class="archive-page">
      <BlogPageHeader
        variant="band"
        width="wide"
        title="文章归档"
        :description="`共 ${totalArticles} 篇文章，${years.length || 1} 个年份`"
      >
        <template #icon>
          <el-icon><Calendar /></el-icon>
        </template>
        <template #actions>
          <router-link to="/" class="back-link">
            <el-button type="default" plain size="large" round>
              <el-icon><ArrowLeft /></el-icon>
              返回首页
            </el-button>
          </router-link>
        </template>
      </BlogPageHeader>

      <main v-loading="loading" class="archive-main">
        <section class="archive-calendar-panel">
          <div class="year-bar">
            <div>
              <p class="year-eyebrow">写作年表</p>
              <h2 class="year-title">{{ selectedYear }}</h2>
            </div>
            <div class="year-switcher">
              <button
                type="button"
                class="year-btn"
                :disabled="!olderYear"
                @click="olderYear && selectYear(olderYear)"
              >
                上一年
              </button>
              <button
                type="button"
                class="year-btn"
                :disabled="!newerYear"
                @click="newerYear && selectYear(newerYear)"
              >
                下一年
              </button>
            </div>
          </div>

          <div class="month-grid" role="list" aria-label="选择月份">
            <button
              v-for="month in 12"
              :key="month"
              type="button"
              class="month-tile"
              :class="{ active: selectedMonth === month }"
              :aria-pressed="selectedMonth === month"
              role="listitem"
              @click="selectMonth(month)"
            >
              <span class="month-name">{{ month }} 月</span>
              <span class="month-count">{{ monthCount(month) }} 篇</span>
              <span class="month-bar" aria-hidden="true">
                <span :style="{ width: monthBarWidth(monthCount(month)) }"></span>
              </span>
            </button>
          </div>

          <div class="calendar-panel">
            <div class="calendar-head">
              <div>
                <p class="calendar-eyebrow">{{ selectedYear }} 年</p>
                <h3 class="calendar-title">{{ selectedMonth }} 月</h3>
              </div>
              <div class="calendar-actions">
                <span class="calendar-total">{{ monthCount(selectedMonth) }} 篇文章</span>
                <button
                  v-if="selectedDay"
                  type="button"
                  class="month-reset"
                  @click="selectDay(selectedDay)"
                >
                  显示整月
                </button>
              </div>
            </div>

            <div class="weekdays" aria-hidden="true">
              <span v-for="label in weekdayLabels" :key="label">{{ label }}</span>
            </div>

            <div
              class="calendar-days"
              role="grid"
              :aria-label="`${selectedYear} 年 ${selectedMonth} 月文章日历`"
            >
              <template v-for="(cell, index) in calendarCells" :key="index">
                <span v-if="cell === null" class="day day-blank" aria-hidden="true"></span>
                <button
                  v-else
                  type="button"
                  class="day"
                  :class="{
                    'has-articles': dayCount(cell) > 0,
                    active: selectedDay === cell
                  }"
                  :disabled="dayCount(cell) === 0"
                  :aria-label="`${selectedMonth} 月 ${cell} 日，${dayCount(cell)} 篇文章`"
                  :aria-pressed="selectedDay === cell"
                  @click="selectDay(cell)"
                >
                  <span class="day-number">{{ cell }}</span>
                  <span v-if="dayCount(cell)" class="day-count">{{ dayCount(cell) }}</span>
                </button>
              </template>
            </div>
          </div>
        </section>

        <aside class="archive-list">
          <div class="list-head">
            <div>
              <p class="list-eyebrow">{{ selectedDay ? '选中日期' : '选中月份' }}</p>
              <h2 class="list-title">{{ scopeLabel }}</h2>
            </div>
            <span class="list-count">{{ scopeTotal }} 篇</span>
          </div>

          <div v-if="loadingArticles" class="list-loading">加载中…</div>

          <template v-else-if="articles.length > 0">
            <BlogContentCard
              v-for="article in articles"
              :key="article.id"
              tag="article"
              class="archive-article"
              clickable
              @click="goArticle(article.id)"
            >
              <div class="article-date" aria-hidden="true">
                <span class="article-month">{{ articleMonth(article.createTime) }}</span>
                <span class="article-day">{{ articleDay(article.createTime) }}</span>
              </div>
              <div class="article-body">
                <h3 class="article-title">
                  <router-link :to="`/blog/article/${article.id}`">
                    {{ article.title }}
                  </router-link>
                </h3>
                <p v-if="article.summary" class="article-summary">{{ article.summary }}</p>
                <div class="article-meta">
                  <span>{{ article.authorName || '作者' }}</span>
                  <span class="dot-sep">·</span>
                  <span>
                    <el-icon><View /></el-icon>
                    {{ article.viewCount || 0 }}
                  </span>
                  <span class="dot-sep">·</span>
                  <span>
                    <el-icon><ChatDotRound /></el-icon>
                    {{ article.commentCount || 0 }}
                  </span>
                </div>
              </div>
            </BlogContentCard>
          </template>

          <el-empty v-else description="这个时间段还没有文章" />
        </aside>
      </main>
    </div>
  </BlogLayout>
</template>

<script setup lang="ts" name="BlogArchive">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import BlogLayout from '@/components/BlogLayout.vue'
import BlogPageHeader from '@/components/BlogPageHeader.vue'
import BlogContentCard from '@/components/BlogContentCard.vue'
import { getArticleArchive, getArticleCalendar, getArticlesByArchive } from '@/api/blog/article'
import type { Article } from '@/types'
import type { ArticleArchive, ArticleCalendarRow } from '@/types/api'
import { logger } from '@/utils/logger'
import { ArrowLeft, Calendar, ChatDotRound, View } from '@element-plus/icons-vue'

interface ArchiveArticle extends Article {
  createTime?: string
  authorName?: string
  viewCount?: number
  commentCount?: number
}

const router = useRouter()
const weekdayLabels = ['一', '二', '三', '四', '五', '六', '日']

const archiveList = ref<ArticleArchive[]>([])
const calendarRows = ref<ArticleCalendarRow[]>([])
const articles = ref<ArchiveArticle[]>([])
const selectedYear = ref(new Date().getFullYear())
const selectedMonth = ref(12)
const selectedDay = ref<number | null>(null)
const totalArticles = ref(0)
const scopeTotal = ref(0)
const loading = ref(true)
const loadingArticles = ref(false)

const years = computed(() =>
  [...new Set(archiveList.value.map(item => item.archive_date.slice(0, 4)))]
    .map(Number)
    .filter(year => Number.isFinite(year))
    .sort((a, b) => b - a)
)

const displayYears = computed(() =>
  years.value.length > 0 ? years.value : [new Date().getFullYear()]
)

const yearIndex = computed(() => displayYears.value.indexOf(selectedYear.value))
const olderYear = computed(() =>
  yearIndex.value >= 0 ? (displayYears.value[yearIndex.value + 1] ?? null) : null
)
const newerYear = computed(() =>
  yearIndex.value > 0 ? (displayYears.value[yearIndex.value - 1] ?? null) : null
)

const monthCounts = computed(() => {
  const counts = new Map<number, number>()
  for (const row of archiveList.value) {
    if (Number(row.archive_date.slice(0, 4)) !== selectedYear.value) continue
    const month = Number(row.archive_date.slice(5, 7))
    counts.set(month, (counts.get(month) || 0) + Number(row.article_count || 0))
  }
  return counts
})

const maxMonthCount = computed(() => Math.max(1, ...monthCounts.value.values()))

const dayCounts = computed(() => {
  const counts = new Map<number, number>()
  for (const row of calendarRows.value) {
    if (Number(row.archive_month.slice(5, 7)) !== selectedMonth.value) continue
    counts.set(Number(row.archive_day), Number(row.article_count || 0))
  }
  return counts
})

const calendarCells = computed<(number | null)[]>(() => {
  const firstDay = new Date(selectedYear.value, selectedMonth.value - 1, 1).getDay()
  const offset = (firstDay + 6) % 7
  const daysInMonth = new Date(selectedYear.value, selectedMonth.value, 0).getDate()
  const blanks = Array.from({ length: offset }, () => null)
  const days = Array.from({ length: daysInMonth }, (_, index) => index + 1)
  return [...blanks, ...days]
})

const scopeLabel = computed(() =>
  selectedDay.value
    ? `${selectedYear.value} 年 ${selectedMonth.value} 月 ${selectedDay.value} 日`
    : `${selectedYear.value} 年 ${selectedMonth.value} 月`
)

const monthCount = (month: number) => monthCounts.value.get(month) || 0
const dayCount = (day: number) => dayCounts.value.get(day) || 0
const monthBarWidth = (count: number) =>
  count > 0 ? `${Math.max(6, Math.round((count / maxMonthCount.value) * 100))}%` : '0%'

const articleMonth = (dateString?: string) => (dateString ? dateString.slice(5, 7) : '')
const articleDay = (dateString?: string) => (dateString ? dateString.slice(8, 10) : '')

const goArticle = (id?: number | string) => {
  if (id) router.push(`/blog/article/${id}`)
}

const normalizeArchive = (row: ArticleArchive): ArticleArchive => ({
  archive_date: String(row.archive_date || ''),
  article_count: Number(row.article_count || 0)
})

const normalizeCalendar = (row: ArticleCalendarRow): ArticleCalendarRow => ({
  archive_month: String(row.archive_month || ''),
  archive_day: Number(row.archive_day || 0),
  article_count: Number(row.article_count || 0)
})

const loadCalendar = async () => {
  try {
    const response = await getArticleCalendar(selectedYear.value)
    calendarRows.value = (response.data || []).map(normalizeCalendar)
  } catch (error) {
    logger.error('获取文章日历失败:', error)
    calendarRows.value = []
  }
}

const loadArticles = async () => {
  try {
    loadingArticles.value = true
    const day = selectedDay.value ?? undefined
    const response = await getArticlesByArchive(selectedYear.value, selectedMonth.value, {
      pageNum: 1,
      pageSize: 200,
      day
    })
    articles.value = response.rows || response.data || []
    scopeTotal.value = response.total || articles.value.length
  } catch (error) {
    logger.error('获取归档文章失败:', error)
    articles.value = []
    scopeTotal.value = 0
  } finally {
    loadingArticles.value = false
  }
}

const selectMonth = async (month: number) => {
  selectedMonth.value = month
  selectedDay.value = null
  await loadArticles()
}

const selectDay = async (day: number | null) => {
  if (day === null) return
  if (dayCount(day) === 0) return
  selectedDay.value = selectedDay.value === day ? null : day
  await loadArticles()
}

const selectYear = async (year: number) => {
  selectedYear.value = year
  selectedDay.value = null
  await loadCalendar()

  const latestMonthWithArticles = [...monthCounts.value.entries()]
    .filter(([, count]) => count > 0)
    .sort((a, b) => b[0] - a[0])[0]?.[0]
  selectedMonth.value = latestMonthWithArticles || 12
  await loadArticles()
}

const loadArchive = async () => {
  try {
    loading.value = true
    const response = await getArticleArchive()
    archiveList.value = (response.data || []).map(normalizeArchive)
    totalArticles.value = archiveList.value.reduce(
      (total, item) => total + Number(item.article_count || 0),
      0
    )
    await selectYear(displayYears.value[0])
  } catch (error) {
    logger.error('获取归档数据失败:', error)
    await selectYear(new Date().getFullYear())
  } finally {
    loading.value = false
  }
}

onMounted(loadArchive)
</script>

<style scoped>
.archive-page {
  min-height: 100vh;
  padding-top: var(--mo-sp-10);
  background: var(--mo-n50);
}

.back-link {
  text-decoration: none;
}

.archive-main {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 360px;
  gap: var(--mo-sp-7);
  max-width: var(--mo-page-width-wide);
  margin: 0 auto;
  padding: var(--mo-sp-7);
}

.archive-calendar-panel {
  min-width: 0;
}

.year-bar {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--mo-sp-5);
  margin-bottom: var(--mo-sp-5);
}

.year-eyebrow,
.list-eyebrow,
.calendar-eyebrow {
  margin: 0 0 var(--mo-sp-1);
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
  font-weight: 600;
  letter-spacing: 0.08em;
}

.year-title {
  margin: 0;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-5xl);
  font-weight: 700;
  line-height: 1;
}

.year-switcher {
  display: flex;
  gap: var(--mo-sp-2);
}

.year-btn,
.month-reset {
  padding: var(--mo-sp-2) var(--mo-sp-3);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  background: var(--mo-n0);
  color: var(--mo-n600);
  font-size: var(--mo-fs-sm);
  cursor: pointer;
}

.year-btn:hover:not(:disabled),
.month-reset:hover {
  border-color: var(--mo-p300);
  color: var(--mo-p700);
}

.year-btn:disabled {
  cursor: not-allowed;
  opacity: 0.4;
}

.month-grid {
  display: grid;
  grid-template-columns: repeat(6, minmax(0, 1fr));
  gap: var(--mo-sp-2);
  margin-bottom: var(--mo-sp-6);
}

.month-tile {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-1);
  padding: var(--mo-sp-3);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  background: var(--mo-n0);
  text-align: left;
  cursor: pointer;
}

.month-tile:hover {
  border-color: var(--mo-p300);
}

.month-tile.active {
  border-color: var(--mo-p600);
  background: var(--mo-p50);
}

.month-name {
  color: var(--mo-n800);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-md);
  font-weight: 600;
}

.month-count {
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
}

.month-bar {
  display: block;
  height: 3px;
  margin-top: var(--mo-sp-1);
  overflow: hidden;
  border-radius: var(--mo-r-full);
  background: var(--mo-n100);
}

.month-bar span {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--mo-p600);
}

.calendar-panel {
  padding: var(--mo-sp-5);
  border: 1px solid var(--mo-n200);
  border-radius: var(--mo-r-md);
  background: var(--mo-n0);
}

.calendar-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--mo-sp-4);
  margin-bottom: var(--mo-sp-5);
}

.calendar-title {
  margin: 0;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-3xl);
  font-weight: 700;
  line-height: 1;
}

.calendar-actions {
  display: flex;
  align-items: center;
  gap: var(--mo-sp-3);
}

.calendar-total,
.list-count {
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
}

.weekdays,
.calendar-days {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 2px;
}

.weekdays {
  margin-bottom: var(--mo-sp-1);
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
  text-align: center;
}

.weekdays span {
  padding: var(--mo-sp-1) 0;
}

.day {
  position: relative;
  display: flex;
  min-height: 56px;
  align-items: flex-start;
  justify-content: center;
  padding: var(--mo-sp-2);
  border: 1px solid transparent;
  border-radius: var(--mo-r-sm);
  background: transparent;
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
  cursor: default;
}

.day.has-articles {
  border-color: var(--mo-n100);
  background: var(--mo-n50);
  color: var(--mo-n700);
  cursor: pointer;
}

.day.has-articles:hover {
  border-color: var(--mo-p300);
}

.day.active {
  border-color: var(--mo-p600);
  background: var(--mo-p50);
  color: var(--mo-p700);
}

.day:disabled {
  opacity: 1;
}

.day-number {
  line-height: 1.2;
}

.day-count {
  position: absolute;
  right: var(--mo-sp-1);
  bottom: var(--mo-sp-1);
  color: var(--mo-p600);
  font-size: var(--mo-fs-xs);
  font-weight: 700;
}

.day-blank {
  min-height: 56px;
}

.archive-list {
  min-width: 0;
}

.list-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: var(--mo-sp-4);
  margin-bottom: var(--mo-sp-4);
  padding-bottom: var(--mo-sp-3);
  border-bottom: 1px solid var(--mo-n200);
}

.list-title {
  margin: 0;
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 700;
}

.list-loading {
  padding: var(--mo-sp-6) 0;
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
}

.archive-article {
  display: grid;
  grid-template-columns: 48px minmax(0, 1fr);
  gap: var(--mo-sp-4);
  margin-bottom: var(--mo-sp-3);
  padding: var(--mo-sp-4);
}

.article-date {
  display: flex;
  flex-direction: column;
  gap: var(--mo-sp-1);
  padding-right: var(--mo-sp-2);
  border-right: 1px solid var(--mo-n200);
  color: var(--mo-n500);
}

.article-month {
  font-size: var(--mo-fs-xs);
}

.article-day {
  color: var(--mo-n700);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-xl);
  font-weight: 700;
  line-height: 1;
}

.article-body {
  min-width: 0;
}

.article-title {
  margin: 0 0 var(--mo-sp-2);
  color: var(--mo-n900);
  font-family: var(--mo-font-reading);
  font-size: var(--mo-fs-lg);
  font-weight: 600;
  line-height: 1.4;
}

.article-title a {
  color: inherit;
  text-decoration: none;
}

.article-title a:hover {
  color: var(--mo-p700);
}

.article-summary {
  display: -webkit-box;
  margin: 0 0 var(--mo-sp-2);
  overflow: hidden;
  color: var(--mo-n500);
  font-size: var(--mo-fs-sm);
  line-height: 1.6;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.article-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--mo-sp-2);
  color: var(--mo-n500);
  font-size: var(--mo-fs-xs);
}

.dot-sep {
  color: var(--mo-n500);
}

html.dark .archive-page {
  background: var(--mo-n900);
}

html.dark .year-title,
html.dark .calendar-title,
html.dark .list-title,
html.dark .month-name,
html.dark .article-title {
  color: var(--mo-n100);
}

html.dark .year-eyebrow,
html.dark .list-eyebrow,
html.dark .calendar-eyebrow,
html.dark .calendar-total,
html.dark .list-count,
html.dark .month-count,
html.dark .article-summary,
html.dark .article-meta {
  color: var(--mo-n400);
}

html.dark .year-btn,
html.dark .month-reset,
html.dark .month-tile,
html.dark .calendar-panel {
  border-color: var(--mo-n700);
  background: var(--mo-n800);
  color: var(--mo-n200);
}

html.dark .month-tile.active,
html.dark .day.active {
  border-color: var(--mo-p400);
  background: var(--mo-p50);
}

html.dark .month-bar {
  background: var(--mo-n700);
}

html.dark .month-bar span {
  background: var(--mo-p400);
}

html.dark .weekdays,
html.dark .calendar-total,
html.dark .day,
html.dark .article-date {
  color: var(--mo-n400);
}

html.dark .day.has-articles {
  border-color: var(--mo-n700);
  background: var(--mo-n700);
  color: var(--mo-n100);
}

html.dark .day.has-articles:hover {
  border-color: var(--mo-p400);
}

html.dark .day.active {
  color: var(--mo-p300);
}

html.dark .day-count {
  color: var(--mo-p300);
}

html.dark .list-head,
html.dark .article-date {
  border-bottom-color: var(--mo-n800);
  border-right-color: var(--mo-n700);
}

html.dark .article-title a:hover {
  color: var(--mo-p300);
}

@media (max-width: 1024px) {
  .archive-main {
    grid-template-columns: minmax(0, 1fr) 320px;
  }

  .month-grid {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

@media (max-width: 768px) {
  .archive-main {
    grid-template-columns: 1fr;
    padding: var(--mo-sp-5) var(--mo-sp-4);
  }

  .month-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }

  .year-title {
    font-size: var(--mo-fs-4xl);
  }

  .day,
  .day-blank {
    min-height: 42px;
  }

  .day {
    padding: var(--mo-sp-1);
  }
}

@media (max-width: 480px) {
  .month-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .year-bar {
    align-items: flex-start;
    flex-direction: column;
  }

  .calendar-panel {
    padding: var(--mo-sp-3);
  }

  .day,
  .day-blank {
    min-height: 36px;
  }
}
</style>
