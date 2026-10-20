import type { App, Directive } from 'vue'
import { useUserStore } from '@/store/user'

// v-permission：页面/元素级角色控制（保留旧语义）
const permission: Directive = {
  mounted(el: HTMLElement, binding) {
    const userStore = useUserStore()
    const { value } = binding
    if (!value) return
    const need = Array.isArray(value) ? value : [value]
    if (!userStore.hasRole(need)) {
      el.parentNode?.removeChild(el)
    }
  }
}

// v-perms（A4 新增）：按钮级权限码控制（读 store.hasPerms，集合来自 GET /system/auth/perms）
const perms: Directive = {
  mounted(el: HTMLElement, binding) {
    const userStore = useUserStore()
    const { value } = binding
    if (!value) return
    const need = Array.isArray(value) ? value : [value]
    if (!userStore.hasPerms(need)) {
      el.parentNode?.removeChild(el)
    }
  }
}

export function setupPermissionDirective(app: App) {
  app.directive('permission', permission)
}

export function setupPermsDirective(app: App) {
  app.directive('perms', perms)
}

export default permission
