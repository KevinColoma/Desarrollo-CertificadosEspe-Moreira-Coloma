#!/bin/bash
# Archivo: inspect_processes.sh. Modulo certificados.
# Lee solo metadatos de dos procesos indicados por la propia sesion Oracle.
# Reutiliza la inspeccion de pipes del diagnostico; no lee sus contenidos.
set -euo pipefail
shopt -s nullglob
[[ $# == 2 && $1 =~ ^[1-9][0-9]*$ && $2 =~ ^[1-9][0-9]*$ ]]
sockets=""
for pid in "$@"; do
    printf 'PID_BEGIN|%s\n' "$pid"
    [[ -d /proc/$pid ]]
    printf 'EXE|%s|' "$pid"
    readlink "/proc/$pid/exe"
    awk -v pid="$pid" '/^(Name|State|PPid|Uid|NSpid):/ {gsub(/[ \t]+/," ");print "STATUS|" pid "|" $0}' "/proc/$pid/status"
    IFS= read -r statline < "/proc/$pid/stat"
    fields="${statline##*) }"
    read -ra stats <<< "$fields"
    printf 'START_TICKS|%s|%s\n' "$pid" "${stats[19]}"
    for ns in pid net; do
        printf 'NAMESPACE|%s|%s|' "$pid" "$ns"
        readlink "/proc/$pid/ns/$ns"
    done
    count=0
    unread=0
    for f in /proc/$pid/fd/*; do
        ((count+=1))
        fd="${f##*/}"
        if ! target=$(readlink "$f" 2>/dev/null); then
            ((unread+=1))
            continue
        fi
        kind=""
        case "$target" in
            pipe:\[*\]) kind=PIPE ;;
            socket:\[*\]) kind=SOCKET ;;
        esac
        if [[ -n "$kind" ]]; then
            inode="${target#*[}"
            inode="${inode%]}"
            flags=$(awk '$1=="flags:" {print $2}' "/proc/$pid/fdinfo/$fd")
            printf 'FD|%s|%s|%s|%s|%s\n' "$pid" "$fd" "$kind" "$inode" "${flags:-UNREADABLE}"
            if [[ "$kind" == SOCKET ]]; then sockets="$sockets $inode"; fi
        fi
    done
    printf 'FD_SUMMARY|%s|total=%s|unreadable=%s\n' "$pid" "$count" "$unread"
    printf 'PID_END|%s\n' "$pid"
done
for proto in tcp tcp6 udp udp6; do
    [[ -r /proc/net/$proto ]]
    awk -v ids="$sockets" -v proto="$proto" 'BEGIN {split(ids,a," ");for(i in a)wanted[a[i]]=1} NR>1 && ($10 in wanted) {print "INET_SOCKET|" proto "|" $10 "|" $2 "|" $3 "|" $4}' "/proc/net/$proto"
done
[[ -r /proc/net/unix ]]
awk -v ids="$sockets" 'BEGIN {split(ids,a," ");for(i in a)wanted[a[i]]=1} NR>1 && ($7 in wanted) {print "UNIX_SOCKET|" $7 "|" $4 "|" $5 "|" $6}' /proc/net/unix
