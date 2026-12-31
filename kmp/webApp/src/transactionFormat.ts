export function countLabel(count: number) {
  return count + (count === 1 ? " transaction" : " transactions")
}
