locals {
  private_core_route_keys = toset([
    "sincronizar_usuario",
    "registrar_reserva",
    "consultar_reservas",
    "consultar_reserva",
    "consultar_asientos_reserva",
    "cancelar_reserva",
    "crear_orden",
    "consultar_orden",
    "agregar_producto_orden",
    "realizar_pago",
  ])

  admin_core_route_keys = toset([
    "admin_consultar_cines",
    "admin_crear_cine",
    "admin_consultar_salas",
    "admin_crear_sala",
    "admin_crear_funcion",
    "admin_cancelar_funcion",
    "admin_consultar_clasificaciones",
    "admin_consultar_generos",
    "admin_consultar_generos_pelicula",
    "admin_agregar_genero_pelicula",
    "admin_quitar_genero_pelicula",
    "admin_cambiar_estado_pelicula",
    "admin_consultar_categorias_producto",
    "admin_crear_categoria_producto",
    "admin_crear_pelicula",
    "admin_crear_producto",
    "admin_editar_cine",
    "admin_editar_pelicula",
    "admin_editar_producto",
    "admin_ajustar_stock",
    "admin_consultar_movimientos_stock",
    "admin_consultar_promociones",
    "admin_crear_promocion",
    "admin_cambiar_estado_promocion",
    "admin_consultar_cupones",
    "admin_crear_cupon",
    "admin_consultar_usuarios",
    "admin_consultar_roles",
    "admin_consultar_roles_usuario",
  ])

  core_lambda_routes = {

    consultar_cartelera = {
      method        = "GET"
      path          = "/movies"
      route_key     = "GET /movies"
      function_name = aws_lambda_function.consultar_cartelera.function_name
      invoke_arn    = aws_lambda_function.consultar_cartelera.invoke_arn
    }
    consultar_pelicula = {
      method        = "GET"
      path          = "/movies/{id}"
      route_key     = "GET /movies/{id}"
      function_name = aws_lambda_function.consultar_cartelera.function_name
      invoke_arn    = aws_lambda_function.consultar_cartelera.invoke_arn
    }


    consultar_funcion = {
      method        = "GET"
      path          = "/showtimes/{id}"
      route_key     = "GET /showtimes/{id}"
      function_name = aws_lambda_function.consultar_funcion.function_name
      invoke_arn    = aws_lambda_function.consultar_funcion.invoke_arn
    }


    buscar_funciones = {
      method        = "GET"
      path          = "/showtimes"
      route_key     = "GET /showtimes"
      function_name = aws_lambda_function.buscar_funciones.function_name
      invoke_arn    = aws_lambda_function.buscar_funciones.invoke_arn
    }


    consultar_asientos = {
      method        = "GET"
      path          = "/showtimes/{showtimeId}/seats"
      route_key     = "GET /showtimes/{showtimeId}/seats"
      function_name = aws_lambda_function.consultar_asientos.function_name
      invoke_arn    = aws_lambda_function.consultar_asientos.invoke_arn
    }


    registrar_reserva = {
      method        = "POST"
      path          = "/reservations"
      route_key     = "POST /reservations"
      function_name = aws_lambda_function.registrar_reserva.function_name
      invoke_arn    = aws_lambda_function.registrar_reserva.invoke_arn
    }


    consultar_reservas = {
      method        = "GET"
      path          = "/users/{userId}/reservations"
      route_key     = "GET /users/{userId}/reservations"
      function_name = aws_lambda_function.consultar_reservas.function_name
      invoke_arn    = aws_lambda_function.consultar_reservas.invoke_arn
    }


    consultar_reserva = {
      method        = "GET"
      path          = "/reservations/{id}"
      route_key     = "GET /reservations/{id}"
      function_name = aws_lambda_function.consultar_reserva.function_name
      invoke_arn    = aws_lambda_function.consultar_reserva.invoke_arn
    }


    consultar_asientos_reserva = {
      method        = "GET"
      path          = "/reservations/{id}/seats"
      route_key     = "GET /reservations/{id}/seats"
      function_name = aws_lambda_function.consultar_asientos_reserva.function_name
      invoke_arn    = aws_lambda_function.consultar_asientos_reserva.invoke_arn
    }


    cancelar_reserva = {
      method        = "POST"
      path          = "/reservations/{id}/cancel"
      route_key     = "POST /reservations/{id}/cancel"
      function_name = aws_lambda_function.liberar_asientos.function_name
      invoke_arn    = aws_lambda_function.liberar_asientos.invoke_arn
    }


    crear_orden = {
      method        = "POST"
      path          = "/reservations/{reservationId}/order"
      route_key     = "POST /reservations/{reservationId}/order"
      function_name = aws_lambda_function.crear_orden.function_name
      invoke_arn    = aws_lambda_function.crear_orden.invoke_arn
    }


    consultar_productos = {
      method        = "GET"
      path          = "/products"
      route_key     = "GET /products"
      function_name = aws_lambda_function.consultar_productos.function_name
      invoke_arn    = aws_lambda_function.consultar_productos.invoke_arn
    }

    sincronizar_usuario = {
      method        = "POST"
      path          = "/users/me"
      route_key     = "POST /users/me"
      function_name = aws_lambda_function.sincronizar_usuario.function_name
      invoke_arn    = aws_lambda_function.sincronizar_usuario.invoke_arn
    }


    consultar_orden = {
      method        = "GET"
      path          = "/orders/{id}"
      route_key     = "GET /orders/{id}"
      function_name = aws_lambda_function.consultar_orden.function_name
      invoke_arn    = aws_lambda_function.consultar_orden.invoke_arn
    }


    agregar_producto_orden = {
      method        = "POST"
      path          = "/orders/{id}/products"
      route_key     = "POST /orders/{id}/products"
      function_name = aws_lambda_function.agregar_producto_orden.function_name
      invoke_arn    = aws_lambda_function.agregar_producto_orden.invoke_arn
    }


    realizar_pago = {
      method        = "POST"
      path          = "/orders/{orderId}/payments"
      route_key     = "POST /orders/{orderId}/payments"
      function_name = aws_lambda_function.realizar_pago.function_name
      invoke_arn    = aws_lambda_function.realizar_pago.invoke_arn
    }

    admin_consultar_cines = {
      method        = "GET"
      path          = "/cinemas"
      route_key     = "GET /cinemas"
      function_name = aws_lambda_function.admin_catalog["consultar-cines"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["consultar-cines"].invoke_arn
    }

    admin_consultar_salas = {
      method        = "GET"
      path          = "/cinemas/{cinemaId}/rooms"
      route_key     = "GET /cinemas/{cinemaId}/rooms"
      function_name = aws_lambda_function.admin_catalog["consultar-salas"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["consultar-salas"].invoke_arn
    }

    admin_crear_sala = {
      method        = "POST"
      path          = "/cinemas/{cinemaId}/rooms"
      route_key     = "POST /cinemas/{cinemaId}/rooms"
      function_name = aws_lambda_function.admin_catalog["crear-sala"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-sala"].invoke_arn
    }

    admin_crear_cine = {
      method        = "POST"
      path          = "/cinemas"
      route_key     = "POST /cinemas"
      function_name = aws_lambda_function.admin_catalog["crear-cine"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-cine"].invoke_arn
    }

    admin_crear_funcion = {
      method        = "POST"
      path          = "/showtimes"
      route_key     = "POST /showtimes"
      function_name = aws_lambda_function.admin_catalog["crear-funcion"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-funcion"].invoke_arn
    }

    admin_cancelar_funcion = {
      method        = "DELETE"
      path          = "/showtimes/{id}"
      route_key     = "DELETE /showtimes/{id}"
      function_name = aws_lambda_function.admin_catalog["cancelar-funcion"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["cancelar-funcion"].invoke_arn
    }

    admin_consultar_clasificaciones = {
      method        = "GET"
      path          = "/classifications"
      route_key     = "GET /classifications"
      function_name = aws_lambda_function.admin_catalog["consultar-clasificaciones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["consultar-clasificaciones"].invoke_arn
    }

    admin_consultar_generos = {
      method        = "GET"
      path          = "/genres"
      route_key     = "GET /genres"
      function_name = aws_lambda_function.admin_catalog["consultar-clasificaciones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["consultar-clasificaciones"].invoke_arn
    }

    admin_consultar_generos_pelicula = {
      method        = "GET"
      path          = "/movies/{id}/genres"
      route_key     = "GET /movies/{id}/genres"
      function_name = aws_lambda_function.admin_catalog["crear-pelicula"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-pelicula"].invoke_arn
    }

    admin_agregar_genero_pelicula = {
      method        = "POST"
      path          = "/movies/{id}/genres"
      route_key     = "POST /movies/{id}/genres"
      function_name = aws_lambda_function.admin_catalog["crear-pelicula"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-pelicula"].invoke_arn
    }

    admin_quitar_genero_pelicula = {
      method        = "DELETE"
      path          = "/movies/{id}/genres/{genreId}"
      route_key     = "DELETE /movies/{id}/genres/{genreId}"
      function_name = aws_lambda_function.admin_catalog["crear-pelicula"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-pelicula"].invoke_arn
    }

    admin_cambiar_estado_pelicula = {
      method        = "PATCH"
      path          = "/movies/{id}/status"
      route_key     = "PATCH /movies/{id}/status"
      function_name = aws_lambda_function.admin_catalog["crear-pelicula"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-pelicula"].invoke_arn
    }

    admin_consultar_categorias_producto = {
      method        = "GET"
      path          = "/product-categories"
      route_key     = "GET /product-categories"
      function_name = aws_lambda_function.admin_catalog["categorias-producto"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["categorias-producto"].invoke_arn
    }

    admin_crear_categoria_producto = {
      method        = "POST"
      path          = "/product-categories"
      route_key     = "POST /product-categories"
      function_name = aws_lambda_function.admin_catalog["categorias-producto"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["categorias-producto"].invoke_arn
    }

    admin_crear_pelicula = {
      method        = "POST"
      path          = "/movies"
      route_key     = "POST /movies"
      function_name = aws_lambda_function.admin_catalog["crear-pelicula"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-pelicula"].invoke_arn
    }

    admin_crear_producto = {
      method        = "POST"
      path          = "/products"
      route_key     = "POST /products"
      function_name = aws_lambda_function.admin_catalog["crear-producto"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-producto"].invoke_arn
    }

    admin_editar_cine = {
      method        = "PUT"
      path          = "/cinemas/{id}"
      route_key     = "PUT /cinemas/{id}"
      function_name = aws_lambda_function.admin_catalog["crear-cine"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-cine"].invoke_arn
    }

    admin_editar_pelicula = {
      method        = "PUT"
      path          = "/movies/{id}"
      route_key     = "PUT /movies/{id}"
      function_name = aws_lambda_function.admin_catalog["crear-pelicula"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-pelicula"].invoke_arn
    }

    admin_editar_producto = {
      method        = "PUT"
      path          = "/products/{id}"
      route_key     = "PUT /products/{id}"
      function_name = aws_lambda_function.admin_catalog["crear-producto"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-producto"].invoke_arn
    }

    admin_ajustar_stock = {
      method        = "POST"
      path          = "/products/{id}/stock"
      route_key     = "POST /products/{id}/stock"
      function_name = aws_lambda_function.admin_catalog["crear-producto"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-producto"].invoke_arn
    }

    admin_consultar_movimientos_stock = {
      method        = "GET"
      path          = "/products/{id}/movements"
      route_key     = "GET /products/{id}/movements"
      function_name = aws_lambda_function.admin_catalog["crear-producto"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["crear-producto"].invoke_arn
    }

    admin_consultar_promociones = {
      method        = "GET"
      path          = "/promotions"
      route_key     = "GET /promotions"
      function_name = aws_lambda_function.admin_catalog["promociones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["promociones"].invoke_arn
    }

    admin_crear_promocion = {
      method        = "POST"
      path          = "/promotions"
      route_key     = "POST /promotions"
      function_name = aws_lambda_function.admin_catalog["promociones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["promociones"].invoke_arn
    }

    admin_cambiar_estado_promocion = {
      method        = "PATCH"
      path          = "/promotions/{id}/status"
      route_key     = "PATCH /promotions/{id}/status"
      function_name = aws_lambda_function.admin_catalog["promociones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["promociones"].invoke_arn
    }

    admin_consultar_cupones = {
      method        = "GET"
      path          = "/promotions/{promotionId}/coupons"
      route_key     = "GET /promotions/{promotionId}/coupons"
      function_name = aws_lambda_function.admin_catalog["promociones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["promociones"].invoke_arn
    }

    admin_crear_cupon = {
      method        = "POST"
      path          = "/promotions/{promotionId}/coupons"
      route_key     = "POST /promotions/{promotionId}/coupons"
      function_name = aws_lambda_function.admin_catalog["promociones"].function_name
      invoke_arn    = aws_lambda_function.admin_catalog["promociones"].invoke_arn
    }

    admin_consultar_usuarios = {
      method        = "GET"
      path          = "/users"
      route_key     = "GET /users"
      function_name = aws_lambda_function.sincronizar_usuario.function_name
      invoke_arn    = aws_lambda_function.sincronizar_usuario.invoke_arn
    }

    admin_consultar_roles = {
      method        = "GET"
      path          = "/roles"
      route_key     = "GET /roles"
      function_name = aws_lambda_function.sincronizar_usuario.function_name
      invoke_arn    = aws_lambda_function.sincronizar_usuario.invoke_arn
    }

    admin_consultar_roles_usuario = {
      method        = "GET"
      path          = "/users/{userId}/roles"
      route_key     = "GET /users/{userId}/roles"
      function_name = aws_lambda_function.sincronizar_usuario.function_name
      invoke_arn    = aws_lambda_function.sincronizar_usuario.invoke_arn
    }
  }
}


resource "aws_apigatewayv2_integration" "core_routes" {
  for_each = local.core_lambda_routes

  api_id                 = aws_apigatewayv2_api.cinemahub.id
  integration_type       = "AWS_PROXY"
  integration_method     = "POST"
  integration_uri        = each.value.invoke_arn
  payload_format_version = "2.0"
  description            = "Integracion HTTP API con Lambda ${each.key}"
}


resource "aws_apigatewayv2_route" "core_routes" {
  for_each           = local.core_lambda_routes
  api_id             = aws_apigatewayv2_api.cinemahub.id
  route_key          = each.value.route_key
  authorization_type = contains(local.private_core_route_keys, each.key) || contains(local.admin_core_route_keys, each.key) ? "JWT" : "NONE"
  authorizer_id      = contains(local.private_core_route_keys, each.key) || contains(local.admin_core_route_keys, each.key) ? aws_apigatewayv2_authorizer.cognito.id : null
  target             = "integrations/${aws_apigatewayv2_integration.core_routes[each.key].id}"
}


resource "aws_lambda_permission" "allow_apigateway_core" {
  for_each = local.core_lambda_routes

  statement_id  = "AllowExecutionFromAPIGateway_${each.key}"
  action        = "lambda:InvokeFunction"
  function_name = each.value.function_name
  principal     = "apigateway.amazonaws.com"
  source_arn    = "${aws_apigatewayv2_api.cinemahub.execution_arn}/*/${each.value.method}${each.value.path}"
}











