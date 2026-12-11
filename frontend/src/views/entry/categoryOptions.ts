import type { CategoryNode } from '../../api/categories'

export function categoryOptions(categories: CategoryNode[], allowParents: boolean) {
  return categories.filter((category) => allowParents || category.children.length > 0).map((category) => ({
    value: category.id,
    label: category.name,
    children: category.children.map((child) => ({ value: child.id, label: child.name })),
  }))
}
