module placement
open disks

pred allStored { all r: Replica | some copies.r }

placement: run { allStored } for exactly 3 Replica, exactly 2 Disk
feasible: run { allStored } for exactly 2 Replica, exactly 2 Disk
