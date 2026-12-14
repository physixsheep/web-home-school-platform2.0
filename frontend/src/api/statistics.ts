import { request } from './http'
import type { StatisticsOverview } from '../types/statistics'

export const statisticsApi = {
  overview() {
    return request<StatisticsOverview>({
      method: 'get',
      url: '/statistics/overview',
    })
  },
}
