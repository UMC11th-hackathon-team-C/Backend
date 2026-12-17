#!/usr/bin/env bash
set -Eeuo pipefail

cd "$(dirname "$0")"
exec 9>/home/ubuntu/.muldeum-deploy.lock
flock -w 180 9

app=/home/ubuntu/app.jar
backup=/home/ubuntu/app.jar.previous
switched=false

healthy() {
    for attempt in {1..30}; do
        if sudo -n systemctl is-active --quiet muldeum &&
            curl --fail --silent --max-time 3 http://127.0.0.1:8080/health > /dev/null; then
            return 0
        fi
        sleep 2
    done
    return 1
}

rollback() {
    trap - ERR HUP INT TERM
    echo "Deployment failed. Restoring previous JAR."
    sudo -n journalctl -u muldeum -n 50 --no-pager || true
    if "$switched"; then
        sudo -n systemctl stop muldeum || true
        cp "$backup" "$app"
        sudo -n systemctl start muldeum
        if healthy; then
            echo "Previous JAR restored."
        else
            echo "Rollback health check failed." >&2
        fi
    fi
    exit 1
}

sha256sum --check app.jar.sha256
test -s "$app"
test -w "$app"
sudo -n systemctl is-active --quiet muldeum
sudo -n true
cp "$app" "$backup"
cp app.jar /home/ubuntu/app.jar.next

trap rollback ERR HUP INT TERM
switched=true
sudo -n systemctl stop muldeum
mv /home/ubuntu/app.jar.next "$app"
sudo -n systemctl start muldeum
healthy
trap - ERR HUP INT TERM
echo "Deployment succeeded."
