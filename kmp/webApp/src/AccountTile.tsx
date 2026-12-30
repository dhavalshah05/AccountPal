import {
  Banknote, BriefcaseBusiness, ChartNoAxesCombined, Landmark, Plane,
  ShoppingBasket, Wallet, type LucideIcon,
} from "lucide-react"

const icons: Record<string, [LucideIcon, string]> = {
  Cash: [Banknote, "mint"],
  Groceries: [ShoppingBasket, "peach"],
  "HDFC Bank": [Landmark, "blue"],
  Investments: [ChartNoAxesCombined, "purple"],
  "Old Wallet": [Wallet, "gray"],
  Salary: [BriefcaseBusiness, "pink"],
  Travel: [Plane, "cyan"],
}

export function AccountTile({ name }: { name: string }) {
  const [Icon, color] = Object.hasOwn(icons, name) ? icons[name] : [Wallet, "purple"]
  return <span className={"tile " + color}><Icon size={21} /></span>
}
