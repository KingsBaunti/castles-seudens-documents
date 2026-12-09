#Веб интерфейс
ui = true

api_addr = "http://127.0.0.1:8200"

#Защита от выгрузки в swap
disable_mlock = false

#Постоянное файловое хранилище внутри контейнера
storage "file" {
    path = "/vault/file"
    }

#Сетевое подключение
listener "tcp" {
    address = "0.0.0.0:8200"
    tls_disable = true
    }