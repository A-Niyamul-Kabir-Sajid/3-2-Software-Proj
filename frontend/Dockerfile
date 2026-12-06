FROM nginx:stable-alpine
COPY . /usr/share/nginx/html/
CMD ["sh", "-ec", "printf 'window.APP_CONFIG = { API_BASE: \"%s/api/v1\" };\n' \"${API_ORIGIN:?Set API_ORIGIN}\" > /usr/share/nginx/html/js/config.js && exec nginx -g 'daemon off;'"]
