package dev.cwd.accountpal

import org.springframework.stereotype.Controller
import org.springframework.web.bind.annotation.GetMapping

@Controller
class WebController {
	@GetMapping("/", "/login")
	fun index() = "forward:/index.html"
}
