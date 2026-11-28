package br.edu.uniamerica.parceiro_auto.controller;

import br.edu.uniamerica.parceiro_auto.controller.dto.ApiResponse;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.AuthResponseDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.UserRequestDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.UserResponseDTO;
import br.edu.uniamerica.parceiro_auto.controller.dto.mapper.UserMapper;
import br.edu.uniamerica.parceiro_auto.entity.User;
import br.edu.uniamerica.parceiro_auto.exception.ResourceNotFoundException;
import br.edu.uniamerica.parceiro_auto.security.JwtService;
import br.edu.uniamerica.parceiro_auto.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import br.edu.uniamerica.parceiro_auto.controller.dto.user.UserRegistrationDTO;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@Tag(name = "Usuários")
@RestController
@RequestMapping("api/users")
public class UserController {
    private final UserService userService;
    private final JwtService jwtService;

    public UserController(UserService userService, JwtService jwtService) {
        this.userService = userService;
        this.jwtService = jwtService;
    }

    // Endpoint para criar um novo usuario
    // Devolve 201 CREATED com o token: o usuario ja entra no sistema sem precisar logar de novo.
    // POST localhost:8080/api/users
    @PostMapping
    @Operation(summary = "Cadastrar usuário")
    @SecurityRequirements // rota publica: no Swagger aparece sem cadeado
    @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "201", description = "Criado com sucesso", useReturnTypeSchema = true)
    public ResponseEntity<ApiResponse<AuthResponseDTO>> create(@Valid @RequestBody UserRegistrationDTO dto) {
        User user = userService.createUser(dto.login(), dto.password(), dto.name());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new ApiResponse<>("Usuario criado com sucesso!", authResponse(user)));
    }

    // Endpoint para autenticar um usuario
    // Devolve 200 OK com o token JWT; login ou senha errados devolvem 401.
    // POST localhost:8080/api/users/login
    @PostMapping("/login")
    @Operation(summary = "Autenticar usuário")
    @SecurityRequirements // rota publica: no Swagger aparece sem cadeado
    public ResponseEntity<ApiResponse<AuthResponseDTO>> authenticate(@Valid @RequestBody UserRequestDTO dto) {
        User user = userService.authenticate(dto.login(), dto.password());

        if (user == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Login ou senha invalidos!");
        }

        return ResponseEntity.ok(new ApiResponse<>("Login realizado com sucesso!", authResponse(user)));
    }

    private AuthResponseDTO authResponse(User user) {
        return new AuthResponseDTO(jwtService.generateToken(user), UserMapper.toResponseDTO(user));
    }

    // Usuario dono do token. O front chama depois de um F5 para recarregar o nome.
    // O logout e feito so no front (apaga o token), porque o servidor nao guarda sessao.
    // GET localhost:8080/api/users/me
    @GetMapping("/me")
    @Operation(summary = "Usuário autenticado")
    public ResponseEntity<ApiResponse<UserResponseDTO>> currentUser(@AuthenticationPrincipal Long userId) {
        var user = userService.findById(userId).orElseThrow(() ->
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sessao expirada. Entre novamente."));
        return ResponseEntity.ok(new ApiResponse<>("Usuario autenticado", UserMapper.toResponseDTO(user)));
    }

    // Endpoint para buscar um usuario pelo id
    // Queremos devolver 200 OK, que e o status generico para sucesso.
    // GET localhost:8080/api/users/{id}
    @GetMapping("/{id}")
    @Operation(summary = "Buscar usuário por ID")
    public ResponseEntity<ApiResponse<UserResponseDTO>> findById(@PathVariable Long id) {
        User user = userService.findById(id)
                .orElseThrow(
                        () -> new ResourceNotFoundException("Usuario nao econtrado!")
                );

        return ResponseEntity.ok(new ApiResponse<>("Usuario encontrado com sucesso!", UserMapper.toResponseDTO(user)));
    }

    // Endpoint para buscar um usuario pelo login
    // Queremos devolver 200 OK, que e o status generico para sucesso.
    // GET localhost:8080/api/users?login={login}
    @GetMapping
    @Operation(summary = "Buscar usuário por login")
    public ResponseEntity<ApiResponse<UserResponseDTO>> findByLogin(@RequestParam String login) {
        User user = userService.findByLogin(login);

        if(user == null) {
            throw new ResourceNotFoundException("Usuario nao encontrado!");
        }

        return ResponseEntity.ok(new ApiResponse<>("Usuario encontrado com sucesso!", UserMapper.toResponseDTO(user)));
    }
}
