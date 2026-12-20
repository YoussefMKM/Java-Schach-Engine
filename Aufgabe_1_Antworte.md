# Antworte
## 1)


```
youssefmkm@fedora:~/Projects/VNS/projekt1$ sudo docker images | grep vns-a1
vns-a1-single:latest                               b799a7bc508f        791MB          222MB        
vns-a1:latest                                      1fb84991af66        503MB          126MB
```
> copied from terminal, where vns-a1-single is the one that is single Stage

Two stage docker file starts by compiling and packaging a1.jar in stage1, then in stage 2 it starts fresh from a JRE-only image (eclipse-temurin:25-jre) and copies only a1.jar. everything in stage 1 is not used, that's ehy the image size is bugger than the single stage one.

## 2)
Container wurde nochmal gebuildet und mit die neue Arguments ausgeführt.
```
youssefmkm@fedora:~/Projects/VNS/projekt1$ sudo docker run --rm --cpus=2 vns-a1 cpus
2
youssefmkm@fedora:~/Projects/VNS/projekt1$ sudo docker run --rm --cpuset-cpus=0,1 vns-a1 cpus
2
```

`--cpus=2` only gets a "budget" of 2 CPUs worth of time per scheduling period (in other words, we get 200ms of CPU time per 100ms of real time). it can be run on any cpu on the host and gets throtteled because of the budget set earlier by `--cpus=2`

`--cpuset-cpus=0,1` will ONLY use 100% of the physical cpu cores 0 and 1. unlike `--cpus=2` there is no "budget".

`--cpuset-cpus` is better over because using the same cores across all runs makes comparisons repeatable. `--cpus=2` gives no control if a thread goes to another core or stays on one that already has a thread runnig, which can impact benchmarks.

## 3)
```
youssefmkm@fedora:~$ cd /home/youssefmkm/Projects/VNS
youssefmkm@fedora:~/Projects/VNS$ sudo docker info
.
.
.
 Operating System: Fedora Linux 45 (Forty Five)
 OSType: linux
 Architecture: x86_64
 CPUs: 16
.
.
.
youssefmkm@fedora:~/Projects/VNS$ lscpu -e
CPU NODE SOCKET CORE L1d:L1i:L2:L3 ONLINE    MAXMHZ   MINMHZ       MHZ
  0    0      0    0 0:0:0:0          yes 5100.0000 400.0000 1746.9410
  1    0      0    1 4:4:1:0          yes 5100.0000 400.0000 1799.4709
  2    0      0    2 16:16:4:0        yes 5100.0000 400.0000 1400.0000
  3    0      0    3 20:20:5:0        yes 5100.0000 400.0000 1798.7180
  4    0      0    4 24:24:6:0        yes 5100.0000 400.0000 1775.3719
  5    0      0    5 28:28:7:0        yes 5100.0000 400.0000 1800.0000
  6    0      0    6 2:0              yes 4400.0000 400.0000 1300.1840
  7    0      0    7 18:18:2:0        yes 4400.0000 400.0000 1233.4260
  8    0      0    8 2:0              yes 4400.0000 400.0000 1296.5710
  9    0      0    9 22:22:2:0        yes 4400.0000 400.0000 1307.2000
 10    0      0   10 3:0              yes 4400.0000 400.0000 1302.4399
 11    0      0   11 26:26:3:0        yes 4400.0000 400.0000  400.0000
 12    0      0   12 3:0              yes 4400.0000 400.0000 1494.1890
 13    0      0   13 30:30:3:0        yes 4400.0000 400.0000 1291.6660
 14    0      0   14 64:64:8          yes 2500.0000 400.0000  400.0000
 15    0      0   15 66:66:8          yes 2500.0000 400.0000  400.0000

```

- CPUs 0–5: 6 P-cores (up to 5.1 GHz)
- CPUs 6–13: 8 E-cores (up to 4.4 GHz)
- CPUs 14–15: 2 LP-E cores (up to 2.5 GHz)

für die linux version, containers laufen wie einen normalen Linux prozess, also kein VM oder hypervisor wie beim windows. 
`--cpuset-cpus` nutzt bei Linux die echte cpu kerne, anstatt virtuelle CPUs, die noise/jitter in unserem benchmarks hinzufügen.

für unsere benchmarks werden wir nur P oder E cores benutzen, sodass die ergebnisse gleich verteilt über derselben art von cores sind.