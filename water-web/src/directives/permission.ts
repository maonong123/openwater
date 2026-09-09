import type { App, Directive } from 'vue'
import { useUserStore } from '@/store/user'

const permission: Directive = {
  mounted(el: HTMLElement, binding) {
    const userStore = useUserStore()
    const { value } = binding
    if (!value) return
    const roles = Array.isArray(value) ? value : [value]
    if (!userStore.hasRole(roles)) {
      el.parentNode?.removeChild(el)
    }
  }
}

export function setupPermissionDirective(app: App) {
  app.directive('permission', permission)
}

export default permission
