module checkStorage
sig Replica {}
sig Disk { copies: set Replica }
fact capacity { all d: Disk | lone d.copies }
assert limited { all d: Disk | #d.copies <= 1 }
check limited for exactly 3 Replica, exactly 2 Disk
assert implied { (all r: Replica | some copies.r) implies some copies }
check implied for exactly 2 Replica, exactly 2 Disk
