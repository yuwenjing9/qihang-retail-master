import request from '@/utils/request'

export interface LoginData {
  username: string
  password: string
  code: string
  uuid: string
}

export interface UserInfo {
  user: {
    userName: string
    avatar: string
  }
  roles: string[]
  permissions: string[]
}

export function login(data: LoginData) {
  return request({
    url: '/sys-api/login',
    method: 'post',
    data,
  })
}

export function getInfo() {
  return request<any, UserInfo>({
    url: '/sys-api/getInfo',
    method: 'get',
  })
}

export function logout() {
  return request({
    url: '/sys-api/logout',
    method: 'post',
  })
}

export interface CaptchaResult {
  captchaEnabled: boolean
  img: string
  uuid: string
  /** 仅本地开发开启 dev.captcha-code 时返回，生产环境不存在 */
  captchaCode?: string
}

export function getCodeImg() {
  return request<any, CaptchaResult>({
    url: '/sys-api/captchaImage',
    method: 'get',
  })
}
