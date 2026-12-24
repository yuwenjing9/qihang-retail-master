import { createRouter, createWebHistory } from 'vue-router'
import type { RouteRecordRaw } from 'vue-router'
import Layout from '@/layout/index.vue'

export const constantRoutes = [
  {
    path: '/redirect',
    component: Layout,
    hidden: true,
    children: [
      {
        path: '/redirect/:path(.*)',
        component: () => import('@/views/redirect/index.vue'),
      },
    ],
  },
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    hidden: true,
    meta: { title: '登录' },
  },
  {
    path: '/401',
    name: 'Page401',
    component: () => import('@/views/error/401.vue'),
    hidden: true,
    meta: { title: '401' },
  },
  {
    path: '/404',
    name: 'Page404',
    component: () => import('@/views/error/404.vue'),
    hidden: true,
    meta: { title: '404' },
  },
  {
    path: '/pos',
    name: 'POS',
    component: () => import('@/views/pos/layout/PosLayout.vue'),
    redirect: '/pos/cashier',
    hidden: true,
    meta: { title: 'POS收银台', icon: 'shopping', requiresAuth: true },
    children: [
      {
        path: 'cashier',
        name: 'PosCashier',
        component: () => import('@/views/pos/index.vue'),
        meta: { title: '收银台', icon: 'shopping' },
      },
      {
        path: 'scan-stock',
        name: 'PosScanStock',
        component: () => import('@/views/pos/scanStock/index.vue'),
        meta: { title: '扫码出入库', icon: 'box' },
      },
      {
        path: 'price-tag',
        name: 'PosPriceTag',
        component: () => import('@/views/pos/priceTag/index.vue'),
        meta: { title: '称重价签', icon: 'scale' },
      },
      {
        path: 'orders',
        name: 'PosOrders',
        component: () => import('@/views/pos/pages/Orders.vue'),
        meta: { title: '订单查询', icon: 'list' },
      },
      {
        path: 'members',
        name: 'PosMembers',
        component: () => import('@/views/pos/pages/Members.vue'),
        meta: { title: '会员管理', icon: 'user' },
      },
      {
        path: 'refund',
        name: 'PosRefund',
        component: () => import('@/views/pos/pages/Refund.vue'),
        meta: { title: '退款管理', icon: 'refund' },
      },
      {
        path: 'reports',
        name: 'PosReports',
        component: () => import('@/views/pos/pages/Reports.vue'),
        meta: { title: '交班结算', icon: 'data-analysis' },
      },
    ],
  },
  {
    path: '/',
    name: 'Index',
    component: Layout,
    redirect: '/index',
    children: [
      {
        path: 'index',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页', icon: 'dashboard' },
      },
      {
        path: 'user/profile',
        name: 'Profile',
        component: () => import('@/views/system/user/profile/index.vue'),
        hidden: true,
        meta: { title: '个人中心' },
      },
      {
        // 桌面端硬件自检/打印设置（浏览器环境打开会显示降级提示）
        path: 'system/hardware',
        name: 'SystemHardware',
        component: () => import('@/views/system/hardware/index.vue'),
        hidden: true,
        meta: { title: '硬件设置' },
      },
      {
        // 用户管理 - 分配角色（隐藏页，由用户列表"分配角色"跳转进入）
        path: 'system/user-auth/role/:userId',
        name: 'UserAuthRole',
        component: () => import('@/views/system/user/authRole.vue'),
        hidden: true,
        meta: { title: '分配角色', activeMenu: '/system/user' },
      },
      {
        // 角色管理 - 分配用户（隐藏页，由角色列表"分配用户"跳转进入）
        path: 'system/role-auth/user/:roleId',
        name: 'RoleAuthUser',
        component: () => import('@/views/system/role/authUser.vue'),
        hidden: true,
        meta: { title: '分配用户', activeMenu: '/system/role' },
      },
      {
        // 角色管理 - 为角色选择用户（分配用户的二级页）
        path: 'system/role-auth/user/:roleId/select',
        name: 'RoleSelectUser',
        component: () => import('@/views/system/role/selectUser.vue'),
        hidden: true,
        meta: { title: '选择用户', activeMenu: '/system/role' },
      },
    ],
  },
  {
    // 桌面端服务托管：独立无框架页面（不带后台侧边栏）——后端没起来时也不该露出管理菜单
    path: '/system/services',
    name: 'SystemServices',
    component: () => import('@/views/system/services/index.vue'),
    hidden: true,
    meta: { title: '服务托管' },
  },
  {
    // 桌面端服务状态：独立整页（状态总览 + 启停 + Java 实时日志），免登录随时可进
    path: '/system/status',
    name: 'SystemStatus',
    component: () => import('@/views/system/status/index.vue'),
    hidden: true,
    meta: { title: '服务状态' },
  },
] as RouteRecordRaw[]

const router = createRouter({
  history: createWebHistory(),
  routes: constantRoutes,
})

export default router
