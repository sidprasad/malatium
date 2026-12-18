module disks

sig Replica {}

sig Disk {
  copies: set Replica
} {
  some copies
  lone copies
}
