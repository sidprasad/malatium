module storage

sig Replica {}
sig Disk { copies: set Replica }

pred allStored { all r: Replica | some copies.r }
pred separated { all d: Disk | lone d.copies }

placement: run { allStored and separated } for exactly 3 Replica, exactly 2 Disk
feasible: run { allStored and separated } for exactly 2 Replica, exactly 2 Disk
