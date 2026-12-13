<template>
  <div class="quartz-cron-builder" :class="{ 'is-user-friendly': userFriendly }">
    <el-form
      ref="form"
      :model="form"
      :label-position="userFriendly ? 'top' : 'right'"
      :label-width="userFriendly ? '0px' : '88px'"
      class="cron-form"
      @submit.native.prevent
    >
      <div v-if="showGenerateType" class="generate-section generate-section--top">
        <div class="generate-row">
          <div class="section-title section-title--inline">{{ userFriendly ? '生效方式' : '调度实例方式' }}</div>
          <el-radio-group v-model="form.generateType" class="generate-radio-group" :disabled="disabled" @change="handleChange">
          <el-radio label="now">{{ userFriendly ? '当天生效' : '立即生成' }}</el-radio>
          <el-radio label="tPlusOne">{{ userFriendly ? '明天生效' : 'T+1生成' }}</el-radio>
          </el-radio-group>
        </div>
      </div>

      <div v-if="showGenerateType" class="schedule-tip-row">
        <template v-if="userFriendly">
          <i class="el-icon-info schedule-tip-row__icon"></i>
          <span class="schedule-tip-row__label">当天生效会安排今天剩余的执行，明天生效则从明天开始执行。</span>
        </template>
        <template v-else>
        <span class="schedule-tip-row__label">调度周期说明</span>
        <el-tooltip
          effect="dark"
          content="立即生成实例对于当天生成的实例范围为[当前时间+5分钟，24:00]，会有5分钟延迟时间。"
          placement="top"
        >
          <i class="el-icon-question schedule-tip-row__icon"></i>
        </el-tooltip>
        </template>
      </div>

      <el-form-item :label="userFriendly ? '生效周期' : '调度周期'" required>
        <el-select
          v-model="form.period"
          class="full-width"
          :placeholder="userFriendly ? '请选择生效周期' : '请选择调度周期'"
          :disabled="disabled"
          @change="handlePeriodChange"
        >
          <el-option v-for="item in visiblePeriodOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
      </el-form-item>

      <template v-if="form.period === 'minute'">
        <el-form-item label="开始时间" required>
          <div class="time-row">
            <el-select v-model="form.startHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'m-sh-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.startMinute" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in minuteOptions" :key="'m-sm-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>

        <el-form-item label="间隔时间" required>
          <el-select v-model="form.minuteInterval" class="full-width" :disabled="disabled" @change="handleChange">
            <el-option v-for="item in minuteIntervalOptions" :key="'m-i-' + item" :label="`${item}分钟`" :value="item" />
          </el-select>
        </el-form-item>

        <el-form-item label="结束时间" required>
          <div class="time-row">
            <el-select v-model="form.endHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'m-eh-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.endMinute" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in minuteOptions" :key="'m-em-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>
      </template>

      <template v-if="form.period === 'hour'">
        <el-form-item label="开始时间" required>
          <div class="time-row">
            <el-select v-model="form.startHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'h-sh-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.startMinute" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in minuteOptions" :key="'h-sm-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>

        <el-form-item label="间隔时间" required>
          <el-select v-model="form.hourInterval" class="full-width" :disabled="disabled" @change="handleChange">
            <el-option v-for="item in hourIntervalOptions" :key="'h-i-' + item" :label="`${item}小时`" :value="item" />
          </el-select>
        </el-form-item>

        <el-form-item label="结束时间" required>
          <div class="time-row">
            <el-select v-model="form.endHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'h-eh-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.endMinute" class="time-select" disabled>
              <el-option label="59" value="59" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>
      </template>

      <template v-if="form.period === 'day'">
        <el-form-item label="具体时间" required>
          <div class="time-row">
            <el-select v-model="form.specificHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'d-h-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.specificMinute" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in minuteOptions" :key="'d-m-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>
      </template>

      <template v-if="form.period === 'week'">
        <el-form-item label="选择星期" required>
          <el-select
            v-model="form.weekDays"
            class="full-width"
            multiple
            collapse-tags
            placeholder="请选择星期"
            :disabled="disabled"
            @change="handleChange"
          >
            <el-option v-for="item in weekOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </el-form-item>

        <el-form-item label="具体时间" required>
          <div class="time-row">
            <el-select v-model="form.specificHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'w-h-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.specificMinute" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in minuteOptions" :key="'w-m-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>
      </template>

      <template v-if="form.period === 'month'">
        <el-form-item label="选择日期" required>
          <el-select
            v-model="form.monthDays"
            class="full-width"
            multiple
            collapse-tags
            placeholder="请选择每月几号"
            :disabled="disabled"
            @change="handleChange"
          >
            <el-option v-for="item in monthDayOptions" :key="'month-' + item" :label="`每月${item}号`" :value="item" />
          </el-select>
        </el-form-item>

        <el-form-item label="具体时间" required>
          <div class="time-row">
            <el-select v-model="form.specificHour" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in hourOptions" :key="'mo-h-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">时</span>
            <el-select v-model="form.specificMinute" class="time-select" :disabled="disabled" @change="handleChange">
              <el-option v-for="item in minuteOptions" :key="'mo-m-' + item" :label="item" :value="item" />
            </el-select>
            <span class="time-unit">分</span>
          </div>
        </el-form-item>
      </template>

      <template v-if="form.period === 'custom'">
        <el-form-item :label="userFriendly ? '生效周期 Cron 表达式' : 'Cron表达式'" required class="custom-cron-item">
          <div class="custom-cron-row">
            <el-input
              v-model="form.customCron"
              class="full-width"
              placeholder="请输入 Quartz Cron，例如：0 0/20 * * * ?"
              :disabled="disabled"
              @input="handleCustomCronInput"
            />
            <el-button
              type="primary"
              plain
              class="cron-preview-btn"
              :disabled="disabled || !form.customCron.trim()"
              @click="toggleCustomPreview"
            >
              {{ customPreviewVisible ? '收起预览' : '预览' }}
            </el-button>
          </div>
          <div v-if="customPreviewVisible" class="custom-preview-panel">
            <div class="custom-preview-title">近 5 次执行时间</div>
            <div v-if="customPreviewError" class="custom-preview-error">{{ customPreviewError }}</div>
            <div v-else-if="customPreviewTimes.length === 0" class="custom-preview-empty">暂无可预览时间</div>
            <ul v-else class="custom-preview-list">
              <li v-for="item in customPreviewTimes" :key="item" class="custom-preview-item">{{ item }}</li>
            </ul>
          </div>
        </el-form-item>
      </template>

      <div v-if="showPreview && !userFriendly" class="cron-preview">
        <div class="preview-label">调度cron表达式</div>
        <el-input :value="cronExpression" readonly class="cron-input" />
      </div>
    </el-form>
  </div>
</template>

<script>
export default {
  name: 'QuartzCronBuilder',
  props: {
    value: { type: String, default: '' },
    disabled: { type: Boolean, default: false },
    showPreview: { type: Boolean, default: true },
    showEffectiveType: { type: Boolean, default: false },
    showGenerateType: { type: Boolean, default: false },
    defaultPeriod: { type: String, default: 'minute' },
    defaultGenerateType: { type: String, default: 'tPlusOne' },
    userFriendly: { type: Boolean, default: false }
  },
  data() {
    return {
      form: this.createDefaultForm(),
      customPreviewVisible: false,
      customPreviewTimes: [],
      customPreviewError: '',
      periodOptions: [
        { label: '分钟', value: 'minute' },
        { label: '小时', value: 'hour' },
        { label: '天', value: 'day' },
        { label: '周', value: 'week' },
        { label: '月', value: 'month' },
        { label: '自定义', value: 'custom' }
      ],
      weekOptions: [
        { label: '星期日', value: 'SUN' },
        { label: '星期一', value: 'MON' },
        { label: '星期二', value: 'TUE' },
        { label: '星期三', value: 'WED' },
        { label: '星期四', value: 'THU' },
        { label: '星期五', value: 'FRI' },
        { label: '星期六', value: 'SAT' }
      ]
    }
  },
  computed: {
    visiblePeriodOptions() {
      return this.userFriendly
        ? this.periodOptions.map(item => item.value === 'custom' ? { ...item, label: '自定义 Cron' } : item)
        : this.periodOptions
    },
    hourOptions() {
      return Array.from({ length: 24 }, (_, index) => this.pad(index))
    },
    minuteOptions() {
      return Array.from({ length: 60 }, (_, index) => this.pad(index))
    },
    minuteIntervalOptions() {
      return [1, 2, 3, 5, 10, 15, 20, 30]
    },
    hourIntervalOptions() {
      return [1, 2, 3, 4, 5, 6, 8, 12]
    },
    monthDayOptions() {
      return Array.from({ length: 31 }, (_, index) => index + 1)
    },
    cronExpression() {
      return this.buildQuartzCron()
    }
  },
  watch: {
    value(newVal) {
      if (newVal !== this.cronExpression) {
        this.syncFormByCron(newVal)
      }
    }
  },
  mounted() {
    this.syncFormByCron(this.value)
    this.emitChange()
  },
  methods: {
    createDefaultForm() {
      return {
        effectiveType: 'cron',
        period: this.defaultPeriod,
        startHour: '00',
        startMinute: '00',
        endHour: '23',
        endMinute: '59',
        minuteInterval: 5,
        hourInterval: 5,
        specificHour: '00',
        specificMinute: '00',
        weekDays: ['WED'],
        monthDays: [5],
        customCron: this.value || '0 0/20 * * * ?',
        generateType: this.defaultGenerateType
      }
    },
    pad(value) {
      return String(value).padStart(2, '0')
    },
    toNumber(value) {
      return Number(String(value).replace(/^0+/, '') || 0)
    },
    syncFormByCron(cron) {
      const normalizedCron = String(cron || '').trim()
      const nextForm = this.createDefaultForm()
      this.customPreviewVisible = false
      this.customPreviewTimes = []
      this.customPreviewError = ''

      if (!normalizedCron) {
        this.form = nextForm
        return
      }

      nextForm.customCron = normalizedCron

      const minuteSameHourMatch = normalizedCron.match(/^0\s+(\d{1,2})-(\d{1,2})\/(\d{1,2})\s+(\d{1,2})\s+\*\s+\*\s+\?$/)
      if (minuteSameHourMatch) {
        nextForm.period = 'minute'
        nextForm.startMinute = this.pad(minuteSameHourMatch[1])
        nextForm.endMinute = this.pad(minuteSameHourMatch[2])
        nextForm.minuteInterval = Number(minuteSameHourMatch[3])
        nextForm.startHour = this.pad(minuteSameHourMatch[4])
        nextForm.endHour = this.pad(minuteSameHourMatch[4])
        this.form = nextForm
        return
      }

      const minuteMatch = normalizedCron.match(/^0\s+(\d{1,2})\/(\d{1,2})\s+(\d{1,2})-(\d{1,2})\s+\*\s+\*\s+\?$/)
      if (minuteMatch) {
        nextForm.period = 'minute'
        nextForm.startMinute = this.pad(minuteMatch[1])
        nextForm.endMinute = '59'
        nextForm.minuteInterval = Number(minuteMatch[2])
        nextForm.startHour = this.pad(minuteMatch[3])
        nextForm.endHour = this.pad(minuteMatch[4])
        this.form = nextForm
        return
      }

      const hourMatch = normalizedCron.match(/^0\s+(\d{1,2})\s+(\d{1,2})-(\d{1,2})\/(\d{1,2})\s+\*\s+\*\s+\?$/)
      if (hourMatch) {
        nextForm.period = 'hour'
        nextForm.startMinute = this.pad(hourMatch[1])
        nextForm.startHour = this.pad(hourMatch[2])
        nextForm.endHour = this.pad(hourMatch[3])
        nextForm.hourInterval = Number(hourMatch[4])
        nextForm.endMinute = '59'
        this.form = nextForm
        return
      }

      const dayMatch = normalizedCron.match(/^0\s+(\d{1,2})\s+(\d{1,2})\s+\*\s+\*\s+\?$/)
      if (dayMatch) {
        nextForm.period = 'day'
        nextForm.specificMinute = this.pad(dayMatch[1])
        nextForm.specificHour = this.pad(dayMatch[2])
        this.form = nextForm
        return
      }

      const weekMatch = normalizedCron.match(/^0\s+(\d{1,2})\s+(\d{1,2})\s+\?\s+\*\s+([A-Z,]+)$/)
      if (weekMatch) {
        nextForm.period = 'week'
        nextForm.specificMinute = this.pad(weekMatch[1])
        nextForm.specificHour = this.pad(weekMatch[2])
        nextForm.weekDays = weekMatch[3].split(',').filter(Boolean)
        this.form = nextForm
        return
      }

      const monthMatch = normalizedCron.match(/^0\s+(\d{1,2})\s+(\d{1,2})\s+([\d,]+)\s+\*\s+\?$/)
      if (monthMatch) {
        nextForm.period = 'month'
        nextForm.specificMinute = this.pad(monthMatch[1])
        nextForm.specificHour = this.pad(monthMatch[2])
        nextForm.monthDays = monthMatch[3].split(',').map(item => Number(item)).filter(item => item >= 1 && item <= 31)
        this.form = nextForm
        return
      }

      nextForm.period = 'custom'
      this.form = nextForm
    },
    handlePeriodChange() {
      this.customPreviewVisible = false
      this.customPreviewTimes = []
      this.customPreviewError = ''
      if (this.form.period === 'hour') {
        this.form.endMinute = '59'
      }
      if (this.form.period === 'custom' && !this.form.customCron) {
        this.form.customCron = this.value || '0 0/20 * * * ?'
      }
      this.handleChange()
    },
    handleChange() {
      this.$nextTick(() => {
        this.emitChange()
      })
    },
    handleCustomCronInput() {
      this.customPreviewVisible = false
      this.customPreviewTimes = []
      this.customPreviewError = ''
      this.handleChange()
    },
    toggleCustomPreview() {
      this.customPreviewVisible = !this.customPreviewVisible
      if (this.customPreviewVisible) {
        this.loadCustomPreview()
      }
    },
    loadCustomPreview() {
      try {
        const nextTimes = this.computeNextExecutions(this.form.customCron, 5)
        this.customPreviewTimes = nextTimes.map(item => this.formatDateTime(item))
        this.customPreviewError = ''
      } catch (error) {
        this.customPreviewTimes = []
        this.customPreviewError = error && error.message ? error.message : '当前表达式暂不支持预览'
      }
    },
    computeNextExecutions(cron, limit = 5) {
      const matcher = this.parseCronExpression(cron)
      const start = new Date()
      start.setMilliseconds(0)
      const results = []
      const cursor = new Date(start.getTime() + 1000)
      // 低频 Cron（如每年一次、闰年2月29日）也必须能返回完整 5 次。
      // 通过按月/日/小时跳过不匹配区间，避免按分钟扫描数十年。
      const deadline = new Date(start)
      deadline.setFullYear(deadline.getFullYear() + 25)

      while (cursor <= deadline && results.length < limit) {
        const minuteDate = new Date(
          cursor.getFullYear(),
          cursor.getMonth(),
          cursor.getDate(),
          cursor.getHours(),
          cursor.getMinutes(),
          0,
          0
        )

        if (this.isMinuteMatched(minuteDate, matcher)) {
          for (const second of matcher.seconds) {
            const candidate = new Date(
              minuteDate.getFullYear(),
              minuteDate.getMonth(),
              minuteDate.getDate(),
              minuteDate.getHours(),
              minuteDate.getMinutes(),
              second,
              0
            )
            if (candidate > start) {
              results.push(candidate)
              if (results.length >= limit) {
                break
              }
            }
          }
        }

        this.advancePreviewCursor(cursor, matcher)
      }

      if (results.length < limit) {
        throw new Error(`25 年内仅找到 ${results.length} 次执行时间，请检查表达式`)
      }
      return results
    },
    advancePreviewCursor(cursor, matcher) {
      const month = cursor.getMonth() + 1
      const dayOfMonth = cursor.getDate()
      const quartzDay = cursor.getDay() === 0 ? 1 : cursor.getDay() + 1
      const domMatched = matcher.domAny || matcher.dayOfMonth.includes(dayOfMonth)
      const dowMatched = matcher.dowAny || matcher.dayOfWeek.includes(quartzDay)
      const dayMatched = matcher.domAny && matcher.dowAny
        ? true
        : matcher.domAny ? dowMatched : matcher.dowAny ? domMatched : domMatched && dowMatched

      if (!matcher.month.includes(month) || !dayMatched) {
        cursor.setDate(cursor.getDate() + 1)
        cursor.setHours(0, 0, 0, 0)
      } else if (!matcher.hours.includes(cursor.getHours())) {
        cursor.setHours(cursor.getHours() + 1, 0, 0, 0)
      } else {
        cursor.setMinutes(cursor.getMinutes() + 1, 0, 0)
      }
    },
    parseCronExpression(cron) {
      const parts = String(cron || '').trim().split(/\s+/)
      if (parts.length !== 6) {
        throw new Error('仅支持 6 位 Quartz Cron 表达式预览')
      }

      const [second, minute, hour, dayOfMonth, month, dayOfWeek] = parts
      const domAny = dayOfMonth === '?'
      const dowAny = dayOfWeek === '?'

      return {
        seconds: this.parseFieldValues(second, 0, 59),
        minutes: this.parseFieldValues(minute, 0, 59),
        hours: this.parseFieldValues(hour, 0, 23),
        dayOfMonth: domAny ? null : this.parseFieldValues(dayOfMonth, 1, 31),
        month: this.parseFieldValues(month, 1, 12, {
          JAN: 1, FEB: 2, MAR: 3, APR: 4, MAY: 5, JUN: 6,
          JUL: 7, AUG: 8, SEP: 9, OCT: 10, NOV: 11, DEC: 12
        }),
        dayOfWeek: dowAny ? null : this.parseFieldValues(dayOfWeek, 1, 7, {
          SUN: 1, MON: 2, TUE: 3, WED: 4, THU: 5, FRI: 6, SAT: 7
        }),
        domAny,
        dowAny
      }
    },
    parseFieldValues(expression, min, max, aliasMap = null) {
      if (expression === '*') {
        return this.createRange(min, max)
      }
      const values = new Set()
      const segments = expression.split(',')

      segments.forEach(segment => {
        const trimmed = segment.trim()
        if (!trimmed) {
          return
        }

        const [rangePart, stepPart] = trimmed.split('/')
        const step = stepPart ? Number(stepPart) : 1
        if (!Number.isInteger(step) || step <= 0) {
          throw new Error('Cron 步长配置非法，无法预览')
        }

        let start = min
        let end = max
        if (rangePart !== '*') {
          if (rangePart.includes('-')) {
            const [rangeStart, rangeEnd] = rangePart.split('-')
            start = this.parseCronToken(rangeStart, aliasMap)
            end = this.parseCronToken(rangeEnd, aliasMap)
          } else {
            start = this.parseCronToken(rangePart, aliasMap)
            end = stepPart ? max : start
          }
        }

        if (start < min || end > max || start > end) {
          throw new Error('Cron 范围配置非法，无法预览')
        }

        for (let current = start; current <= end; current += step) {
          values.add(current)
        }
      })

      return Array.from(values).sort((a, b) => a - b)
    },
    parseCronToken(token, aliasMap = null) {
      const normalized = String(token || '').trim().toUpperCase()
      if (aliasMap && Object.prototype.hasOwnProperty.call(aliasMap, normalized)) {
        return aliasMap[normalized]
      }
      const value = Number(normalized)
      if (!Number.isInteger(value)) {
        throw new Error('Cron 包含暂不支持的字符，无法预览')
      }
      return value
    },
    createRange(start, end) {
      return Array.from({ length: end - start + 1 }, (_, index) => start + index)
    },
    isMinuteMatched(date, matcher) {
      const month = date.getMonth() + 1
      const hour = date.getHours()
      const minute = date.getMinutes()
      const dayOfMonth = date.getDate()
      const jsDay = date.getDay()
      const quartzDay = jsDay === 0 ? 1 : jsDay + 1

      if (!matcher.month.includes(month) || !matcher.hours.includes(hour) || !matcher.minutes.includes(minute)) {
        return false
      }

      const domMatched = matcher.domAny ? true : matcher.dayOfMonth.includes(dayOfMonth)
      const dowMatched = matcher.dowAny ? true : matcher.dayOfWeek.includes(quartzDay)

      if (matcher.domAny && matcher.dowAny) {
        return true
      }
      if (matcher.domAny) {
        return dowMatched
      }
      if (matcher.dowAny) {
        return domMatched
      }
      return domMatched && dowMatched
    },
    formatDateTime(date) {
      const year = date.getFullYear()
      const month = this.pad(date.getMonth() + 1)
      const day = this.pad(date.getDate())
      const hour = this.pad(date.getHours())
      const minute = this.pad(date.getMinutes())
      const second = this.pad(date.getSeconds())
      return `${year}-${month}-${day} ${hour}:${minute}:${second}`
    },
    buildQuartzCron() {
      const period = this.form.period
      const startHour = this.toNumber(this.form.startHour)
      const startMinute = this.toNumber(this.form.startMinute)
      const endHour = this.toNumber(this.form.endHour)
      const endMinute = this.toNumber(this.form.endMinute)
      const specificHour = this.toNumber(this.form.specificHour)
      const specificMinute = this.toNumber(this.form.specificMinute)
      switch (period) {
        case 'minute': {
          const interval = Number(this.form.minuteInterval || 5)
          if (startHour === endHour) {
            const safeEndMinute = Math.max(startMinute, endMinute)
            return `0 ${startMinute}-${safeEndMinute}/${interval} ${startHour} * * ?`
          }
          return `0 ${startMinute}/${interval} ${startHour}-${endHour} * * ?`
        }
        case 'hour': {
          const interval = Number(this.form.hourInterval || 1)
          return `0 ${startMinute} ${startHour}-${endHour}/${interval} * * ?`
        }
        case 'day':
          return `0 ${specificMinute} ${specificHour} * * ?`
        case 'week': {
          const days = this.form.weekDays && this.form.weekDays.length ? this.form.weekDays.join(',') : 'WED'
          return `0 ${specificMinute} ${specificHour} ? * ${days}`
        }
        case 'month': {
          const days = this.form.monthDays && this.form.monthDays.length ? this.form.monthDays.join(',') : '5'
          return `0 ${specificMinute} ${specificHour} ${days} * ?`
        }
        case 'custom':
          return this.form.customCron || ''
        default:
          return ''
      }
    },
    emitChange() {
      const cron = this.cronExpression
      const payload = {
        cron,
        period: this.form.period,
        effectiveType: this.form.effectiveType,
        generateType: this.form.generateType,
        config: JSON.parse(JSON.stringify(this.form))
      }
      this.$emit('input', cron)
      this.$emit('change', payload)
    }
  }
}
</script>

<style scoped>
.quartz-cron-builder {
  width: 100%;
  box-sizing: border-box;
  color: #334155;
}

.cron-form,
.full-width,
.cron-input {
  width: 100%;
}

.time-row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 20px minmax(0, 1fr) 20px;
  align-items: center;
  column-gap: 8px;
  width: 100%;
}

.time-select {
  width: 100%;
}

.time-unit {
  font-size: 12px;
  font-weight: 600;
  color: #64748b;
  text-align: center;
}

.generate-section {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid #e8edf5;
}

.generate-section--top {
  margin-top: 0;
  margin-bottom: 16px;
  padding-top: 0;
  padding-bottom: 12px;
  border-top: none;
  border-bottom: 1px solid #e8edf5;
}

.generate-row {
  display: flex;
  align-items: center;
  gap: 16px;
  width: 100%;
}

.generate-radio-group {
  display: inline-flex;
  align-items: center;
  flex-wrap: nowrap;
  gap: 16px;
  min-width: 0;
}

.schedule-tip-row {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: -4px 0 12px;
}

.schedule-tip-row__label {
  font-size: 12px;
  color: #64748b;
}

.schedule-tip-row__icon {
  font-size: 14px;
  color: #909399;
  cursor: pointer;
}

.section-title,
.preview-label {
  margin-bottom: 10px;
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.section-title--inline {
  margin-bottom: 0;
  flex: 0 0 auto;
}

.cron-preview {
  margin-top: 14px;
}

/deep/ .el-form-item {
  margin-bottom: 16px;
}

/* 核心修改：让label垂直居中 */
/deep/ .el-form-item__label {
  display: flex;
  align-items: center;
  color: #334155;
  font-size: 13px;
  font-weight: 600;
  padding-right: 4px;
  min-height: 36px; /* 与输入框高度一致 */
  line-height: 1.4; /* 改为normal，不用固定行高 */
}

/deep/ .el-input__inner {
  height: 36px;
  line-height: 36px;
  border-radius: 6px;
  border: 1px solid #d8e0ee;
  color: #334155;
  font-size: 13px;
}

/deep/ .el-radio {
  margin-right: 0;
  color: #475569;
  font-size: 13px;
  white-space: nowrap;
}

/deep/ .el-radio__label {
  font-size: 13px;
  font-weight: 500;
}

/* 自定义Cron表达式的特殊样式：让输入框宽度自适应，不挤压label */
.custom-cron-item /deep/ .el-form-item__content {
  flex: 1;
  min-width: 0;
}

.custom-cron-row {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
}

.custom-cron-row /deep/ .el-input {
  width: 100%;
}

.cron-preview-btn {
  flex: 0 0 auto;
  min-width: 88px;
}

.custom-preview-panel {
  margin-top: 10px;
  padding: 12px 14px;
  border: 1px solid #d8e0ee;
  border-radius: 8px;
  background: #f8fbff;
}

.custom-preview-title {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.custom-preview-list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.custom-preview-item {
  font-size: 12px;
  line-height: 1.7;
  color: #475569;
}

.custom-preview-error,
.custom-preview-empty {
  font-size: 12px;
  line-height: 1.6;
  color: #7b8aa3;
}

/* AI 工作台使用 userFriendly 模式，预览面板与深色弹窗保持一致。 */
.quartz-cron-builder.is-user-friendly .custom-preview-panel {
  border-color: #303844;
  background: #12171e;
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, .02);
}

.quartz-cron-builder.is-user-friendly .custom-preview-title { color: #dce2ea; }
.quartz-cron-builder.is-user-friendly .custom-preview-item { color: #aeb8c6; }
.quartz-cron-builder.is-user-friendly .custom-preview-error { color: #e1848b; }
.quartz-cron-builder.is-user-friendly .custom-preview-empty { color: #737f8f; }
</style>
