package com.example.Carselling.controller;

import com.example.Carselling.dto.CarDto;
import com.example.Carselling.dto.SearchDto;
import com.example.Carselling.service.CarService;
import com.example.Carselling.service.WishlistService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequiredArgsConstructor
public class CarController {
    
    private final CarService carService;
    private final WishlistService wishlistService;
    
    @GetMapping("/")
    public String home(Model model) {
        try {
            Page<CarDto> recentCars = carService.getAllAvailableCars(0, 6, "createdAt", "desc")
                    .map(carService::convertToDto);
            model.addAttribute("cars", recentCars.getContent());
        } catch (Exception e) {
            // If there's any issue with the database, just pass an empty list
            model.addAttribute("cars", java.util.Collections.emptyList());
        }
        return "index";
    }
    
    @GetMapping("/cars")
    public String listCars(@RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "10") int size,
                          @RequestParam(defaultValue = "createdAt") String sortBy,
                          @RequestParam(defaultValue = "desc") String sortDirection,
                          Model model) {
        
        try {
            Page<CarDto> cars = carService.getAllAvailableCars(page, size, sortBy, sortDirection)
                    .map(carService::convertToDto);
            
            model.addAttribute("cars", cars);
            model.addAttribute("searchDto", new SearchDto());
            model.addAttribute("makes", carService.getAllMakes());
        } catch (Exception e) {
            // If there's any issue with the database, show empty results
            model.addAttribute("cars", org.springframework.data.domain.Page.empty());
            model.addAttribute("searchDto", new SearchDto());
            model.addAttribute("makes", java.util.Collections.emptyList());
        }
        return "cars/list";
    }
    
    @GetMapping("/cars/search")
    public String searchCars(@ModelAttribute SearchDto searchDto, Model model) {
        try {
            Page<CarDto> cars = carService.searchCars(searchDto)
                    .map(carService::convertToDto);
            
            model.addAttribute("cars", cars);
            model.addAttribute("searchDto", searchDto);
            model.addAttribute("makes", carService.getAllMakes());
        } catch (Exception e) {
            // If there's any issue with the database, show empty results
            model.addAttribute("cars", org.springframework.data.domain.Page.empty());
            model.addAttribute("searchDto", searchDto);
            model.addAttribute("makes", java.util.Collections.emptyList());
        }
        return "cars/list";
    }
    
    @GetMapping("/cars/{id}")
    public String carDetails(@PathVariable Long id, Model model) {
        try {
            var car = carService.findAvailableCarById(id)
                    .map(carService::convertToDto)
                    .orElseThrow(() -> new RuntimeException("Car not found"));
            
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            boolean isInWishlist = false;
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getPrincipal())) {
                try {
                    isInWishlist = wishlistService.isInWishlist(id, auth.getName());
                } catch (Exception e) {
                    // Ignore wishlist errors if database is not ready
                    isInWishlist = false;
                }
            }
            
            model.addAttribute("car", car);
            model.addAttribute("isInWishlist", isInWishlist);
        } catch (Exception e) {
            // If car not found or database error, redirect to cars list
            return "redirect:/cars";
        }
        return "cars/details";
    }
    
    @GetMapping("/cars/new")
    public String showCreateForm(Model model) {
        model.addAttribute("carDto", new CarDto());
        return "cars/form";
    }
    
    @PostMapping("/cars/new")
    public String createCar(@Valid @ModelAttribute CarDto carDto,
                           BindingResult bindingResult,
                           RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "cars/form";
        }
        
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            carService.createCar(carDto, auth.getName());
            redirectAttributes.addFlashAttribute("success", "Car listed successfully!");
            return "redirect:/my-cars";
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/cars/new";
        }
    }
    
    @GetMapping("/cars/{id}/edit")
    public String showEditForm(@PathVariable Long id, Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        var car = carService.findById(id)
                .map(carService::convertToDto)
                .orElseThrow(() -> new RuntimeException("Car not found"));
        
                
        if (car.getSellerName() == null || !car.getSellerName().equals(auth.getName())) {
            throw new RuntimeException("You can only edit your own cars");
        }
        
        model.addAttribute("carDto", car);
        return "cars/form";
    }
    
    @PostMapping("/cars/{id}/edit")
    public String updateCar(@PathVariable Long id,
                           @Valid @ModelAttribute CarDto carDto,
                           BindingResult bindingResult,
                           RedirectAttributes redirectAttributes) {
        if (bindingResult.hasErrors()) {
            return "cars/form";
        }
        
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            carService.updateCar(id, carDto, auth.getName());
            redirectAttributes.addFlashAttribute("success", "Car updated successfully!");
            return "redirect:/my-cars";
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/cars/" + id + "/edit";
        }
    }
    
    @PostMapping("/cars/{id}/delete")
    public String deleteCar(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            carService.deleteCar(id, auth.getName());
            redirectAttributes.addFlashAttribute("success", "Car deleted successfully!");
            return "redirect:/my-cars";
        } catch (RuntimeException e) {
            redirectAttributes.addFlashAttribute("error", e.getMessage());
            return "redirect:/my-cars";
        }
    }
    
    @GetMapping("/my-cars")
    public String myCars(Model model) {
        try {
            Authentication auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
                model.addAttribute("cars", java.util.Collections.emptyList());
                return "cars/my-cars";
            }
            
            var cars = carService.findCarsBySeller(auth.getName())
                    .stream()
                    .map(car -> {
                        try {
                            return carService.convertToDto(car);
                        } catch (Exception e) {
                            return null;
                        }
                    })
                    .filter(java.util.Objects::nonNull)
                    .toList();
            
            model.addAttribute("cars", cars);
        } catch (Exception e) {
            // If there's any issue with the database, show empty results
            model.addAttribute("cars", java.util.Collections.emptyList());
        }
        return "cars/my-cars";
    }
    
    @GetMapping("/cars/models/{make}")
    @ResponseBody
    public java.util.List<String> getModelsByMake(@PathVariable String make) {
        return carService.getModelsByMake(make);
    }
}
