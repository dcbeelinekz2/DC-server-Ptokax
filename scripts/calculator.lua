-- Безопасный калькулятор и конвертер размеров (!calc, !bytes) (DCBEELINEKZ)
local sBot = SetMan.GetString(21) or "PtokaX-Bot"

function OnStartup()
    sBot = SetMan.GetString(21) or "PtokaX-Bot"
end

local function safeEval(expr)
    -- Разрешены только цифры, пробелы, точка и операторы + - * / ^ ( ) %
    if not expr:match("^[%d%s%.%+%-%*/%^%(%)%%]+$") then
        return nil, "Недопустимые символы в выражении."
    end
    local fn, err = load("return " .. expr, "calc", "t", {})
    if not fn then return nil, "Ошибка выражения." end
    local ok, res = pcall(fn)
    if not ok or type(res) ~= "number" then
        return nil, "Не удалось вычислить."
    end
    return res, nil
end

function ChatArrival(tUser, sData)
    local msg = sData:match("^%b<>%s+(.-)|?$")
    if not msg then return false end
    local cmd, rest = msg:match("^(%S+)%s*(.*)$")
    if not cmd then return false end
    cmd = cmd:lower()

    if cmd == "!calc" then
        if rest == "" then
            Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !calc (2+2)*5|")
            return true
        end
        local res, err = safeEval(rest)
        if err then
            Core.SendToUser(tUser, "<" .. sBot .. "> " .. err .. "|")
        else
            Core.SendToUser(tUser, "<" .. sBot .. "> " .. rest .. " = " .. tostring(res) .. "|")
        end
        return true
    elseif cmd == "!bytes" then
        local mb = tonumber(rest)
        if not mb or mb < 0 then
            Core.SendToUser(tUser, "<" .. sBot .. "> Использование: !bytes <МБ> (например !bytes 4096)|")
            return true
        end
        local gb = mb / 1024
        local tb = gb / 1024
        local b = mb * 1024 * 1024
        Core.SendToUser(tUser, "<" .. sBot .. "> " .. string.format("%.0f МБ = %.2f ГБ = %.4f ТБ = %.0f Б", mb, gb, tb, b) .. "|")
        return true
    end
    return false
end
